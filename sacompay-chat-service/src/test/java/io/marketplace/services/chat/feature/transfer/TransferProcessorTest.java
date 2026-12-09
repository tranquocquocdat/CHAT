package io.marketplace.services.chat.feature.transfer;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.TestServices;
import io.marketplace.services.chat.client.ai.mapper.UnderstandRequestMapper;
import io.marketplace.services.chat.client.ai.request.UnderstandRequest;
import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.client.banking.mock.Fixtures;
import io.marketplace.services.chat.client.banking.response.FundingAccountOption;
import io.marketplace.services.chat.client.banking.response.Recipient;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.feature.shared.ProcessedTurn;
import io.marketplace.services.chat.mapper.ChatMapper;
import io.marketplace.services.chat.model.api.BeneficiaryOption;
import io.marketplace.services.chat.model.api.DraftChanges;
import io.marketplace.services.chat.model.api.ImageInput;
import io.marketplace.services.chat.model.api.MessageRequest;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.*;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

class TransferProcessorTest {
    private UnderstandResponse noBankMatch(String relation, String fields) throws Exception {
        return json.readValue(
                """
                {"intent":"transfer.domestic","relation":"%s","change_type":"fill","fields":%s,
                 "bank_resolutions":[{"status":"no_match","bankCode":null,"account_no":null,"evidence":[]}]}
                """
                        .formatted(relation, fields),
                UnderstandResponse.class);
    }

    @Test
    void emptyNoMatchStillUsesSavedMotherAndRetainsHerAccountWhenAmountIsAdded() throws Exception {
        TransferDraftState first =
                draft(
                        processor.process(
                                "demo-alice",
                                text("Chuyển mẹ tiền chợ"),
                                null,
                                noBankMatch("new", "{\"payee\":[{\"value\":\"mẹ\"}]}")));
        assertThat(first.bankCode()).isEqualTo("970436");
        assertThat(first.account()).isEqualTo("0123456789");
        assertThat(first.beneficiaryName()).isEqualTo("NGUYEN THI LAN");
        assertThat(first.progress().missingFields()).containsExactly("amount");
        TransferDraftState second =
                draft(
                        processor.process(
                                "demo-alice",
                                text("500k"),
                                first,
                                noBankMatch("continue", "{\"amount\":[{\"value\":500000}]}")));
        assertThat(second.draftId()).isEqualTo(first.draftId());
        assertThat(second.bankCode()).isEqualTo(first.bankCode());
        assertThat(second.account()).isEqualTo(first.account());
        assertThat(second.amount()).isEqualTo(500000);
        assertThat(second.status()).isEqualTo("PENDING_CONFIRM");
    }

    @Test
    void emptyNoMatchKeepsDuplicateSavedMothersAsOptionsInsteadOfPickingOne() throws Exception {
        TransferDraftState result =
                draft(
                        processor.process(
                                "demo-duplicate",
                                text("Chuyển mẹ tiền chợ"),
                                null,
                                noBankMatch("new", "{}")));
        assertThat(result.bank()).isNull();
        assertThat(result.account()).isNull();
        assertThat(result.beneficiaryOptions()).hasSize(2);
    }

    @Test
    void emptyNoMatchDoesNotReplaceAnExplicitUnknownBankWithTheSavedMother() throws Exception {
        TransferDraftState result =
                draft(
                        processor.process(
                                "demo-alice",
                                text("Chuyển mẹ tại ngân hàng không rõ"),
                                null,
                                noBankMatch("new", "{\"bank\":[{\"value\":\"unknown-bank\"}]}")));
        assertThat(result.bank()).isNull();
        assertThat(result.account()).isNull();
    }

    @Test
    void resolvedNapasCodeIsMappedToProviderCodeAndBoundToItsAccount() throws Exception {
        Fixtures data =
                new Fixtures("legacy") {
                    @Override
                    public io.marketplace.services.chat.client.banking.response.BankInfo
                            bankByNapasCode(String code) {
                        return "970436".equals(code)
                                ? new io.marketplace.services.chat.client.banking.response.BankInfo(
                                        "PROVIDER-VCB", "Vietcombank")
                                : null;
                    }

                    @Override
                    public Recipient lookup(String bank, String account) {
                        assertThat(bank).isEqualTo("PROVIDER-VCB");
                        assertThat(account).isEqualTo("0012345678");
                        return new Recipient(bank, account, "OFFICIAL NAME");
                    }
                };
        UnderstandResponse response =
                json.readValue(
                        """
                {"intent":"transfer.domestic","relation":"new","fields":{
                  "bank":[{"value":"wrong alias"}],"account_no":[{"value":"0012345678"}],
                  "amount":[{"value":500000}]},
                 "bank_resolutions":[{"bankCode":"970436","status":"resolved",
                  "account_no":"0012345678","directory_version":1,
                  "evidence":[{"source_type":"chat_text","source_id":"msg_A","value":"VCB"}]}]}
                """,
                        UnderstandResponse.class);
        TransferDraftState result =
                draft(
                        TestServices.transferProcessor(data)
                                .process("demo-empty", text("transfer"), null, response));
        assertThat(result.bankCode()).isEqualTo("PROVIDER-VCB");
        assertThat(result.account()).isEqualTo("0012345678");
        assertThat(result.beneficiaryName()).isEqualTo("OFFICIAL NAME");
    }

    @Test
    void unresolvedOrMismatchedAndMultipleRecipientGroupsCannotUseBankAliases() throws Exception {
        for (String resolutions :
                List.of(
                        "[]",
                        "[{\"bankCode\":null,\"status\":\"unresolved\",\"account_no\":\"0123456789\"}]",
                        "[{\"bankCode\":\"970436\",\"status\":\"ambiguous\",\"account_no\":\"0123456789\"}]",
                        "[{\"bankCode\":\"VCB\",\"status\":\"resolved\",\"account_no\":\"0123456789\"}]",
                        "[{\"bankCode\":\"970436\",\"status\":\"resolved\",\"account_no\":\"9999999999\"}]",
                        "[{\"bankCode\":\"970436\",\"status\":\"resolved\",\"account_no\":\"0123456789\"},"
                                + "{\"bankCode\":\"970422\",\"status\":\"resolved\",\"account_no\":\"0000123456\"}]")) {
            UnderstandResponse response =
                    json.readValue(
                            """
                    {"intent":"transfer.domestic","relation":"new","fields":{
                      "bank":[{"value":"VCB"}],"account_no":[{"value":"0123456789"}]},
                     "bank_resolutions":%s}
                    """
                                    .formatted(resolutions),
                            UnderstandResponse.class);
            TransferDraftState result =
                    draft(processor.process("demo-empty", text("VCB"), null, response));
            assertThat(result.bank()).as(resolutions).isNull();
            assertThat(result.status()).isEqualTo("PENDING_INPUT");
            if (resolutions.contains("0000123456")) {
                assertThat(result.account()).isNull();
            }
        }
    }

    @Test
    void qrBankBinCannotBypassAnUnresolvedOrMismatchedResolution() throws Exception {
        for (String resolution :
                List.of(
                        "{\"bankCode\":null,\"status\":\"conflicting\",\"account_no\":\"0123456789\"}",
                        "{\"bankCode\":\"970436\",\"status\":\"resolved\",\"account_no\":\"9999999999\"}",
                        "{\"bankCode\":\"970436\",\"status\":\"stale\",\"account_no\":\"0123456789\"}")) {
            UnderstandResponse response =
                    json.readValue(
                            """
                    {"intent":"transfer.domestic","relation":"new","fields":{},
                     "image":{"status":"OK","qr_status":"qr_decoded","qr_transfer":{
                       "bank_bin":"970436","account_no":"0123456789","amount":500000}},
                     "bank_resolutions":[%s]}
                    """
                                    .formatted(resolution),
                            UnderstandResponse.class);
            TransferDraftState result =
                    draft(processor.process("demo-empty", image(null), null, response));
            assertThat(result.bank()).as(resolution).isNull();
            assertThat(result.account()).isEqualTo("0123456789");
            assertThat(result.beneficiaryName()).isNull();
        }
    }

    @Test
    void qrUsesAiResolutionInsteadOfInferringBankFromQrBin() throws Exception {
        UnderstandResponse response =
                json.readValue(
                        """
                {"intent":"transfer.domestic","relation":"new","fields":{},
                 "image":{"status":"OK","qr_status":"qr_decoded","qr_transfer":{
                   "bank_bin":"970422","account_no":"0123456789","amount":500000}},
                 "bank_resolutions":[{"bankCode":"970436","status":"resolved",
                   "account_no":"0123456789","directory_version":1,
                   "evidence":[{"source_type":"qr_bin","source_id":"img_A","value":"970436"}]}]}
                """,
                        UnderstandResponse.class);
        TransferDraftState result =
                draft(processor.process("demo-empty", image(null), null, response));
        assertThat(result.bankCode()).isEqualTo("970436");
        assertThat(result.beneficiaryName()).isEqualTo("NGUYEN THI LAN");
        assertThat(result.status()).isEqualTo("PENDING_CONFIRM");
    }

    @BeforeEach
    void useVietnamese() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("vi"));
    }

    private final ObjectMapper json = new ObjectMapper();
    private final Fixtures fixtures = new Fixtures("legacy");
    private final TransferProcessor processor = TestServices.transferProcessor(fixtures);

    @Test
    void typedEditVerifiesTheDraftWithoutAnAiResponse() throws Exception {
        TransferDraftState previous = ready();
        ProcessedTurn result =
                processor.edit(
                        "demo-alice",
                        previous,
                        new DraftChanges()
                                .bankCode(null)
                                .accountNo(null)
                                .amount(600000L)
                                .reference("Updated")
                                .sourceAccountRef(null)
                                .phoneNumber(null));
        assertThat(draft(result).draftId()).isEqualTo(previous.draftId());
        assertThat(draft(result).amount()).isEqualTo(600000);
        assertThat(draft(result).beneficiaryName()).isNotBlank();
        assertThat(draft(result).status()).isEqualTo("PENDING_CONFIRM");
        assertThat(previous.amount()).isEqualTo(500000);
        assertThatThrownBy(
                        () ->
                                processor.edit(
                                        "demo-alice",
                                        previous,
                                        new DraftChanges()
                                                .bankCode(null)
                                                .accountNo(null)
                                                .amount(null)
                                                .reference(null)
                                                .sourceAccountRef(null)
                                                .phoneNumber("0981234567")))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void amountQuestionIncludesVerifiedAccountAndBank() throws Exception {
        ProcessedTurn result =
                processor.process(
                        "demo-alice", text("Chuyển mẹ tiền chợ"), null, ai("new", Map.of()));
        TransferDraftState value = draft(result);
        assertThat(value.progress().missingFields()).containsExactly("amount");
        assertThat(result.text())
                .isEqualTo(
                        "Quý khách cung cấp số tiền cần chuyển cho "
                                + value.account()
                                + " tại "
                                + value.bank().name()
                                + " nhé.");
    }

    @Test
    void missingAllTransferDetailsAsksForAllThreeWithoutOfferingTheWholeAddressBook()
            throws Exception {
        ProcessedTurn result =
                processor.process(
                        "demo-alice", text("Chuyển tiền giúp tôi"), null, ai("new", Map.of()));
        TransferDraftState value = draft(result);
        assertThat(value.progress().missingFields()).contains("bank", "account_no", "amount");
        assertThat(value.beneficiaryOptions()).isEmpty();
        assertThat(result.text())
                .contains(
                        "Sami cần thêm thông tin:",
                        "Số tiền cần chuyển",
                        "Số tài khoản thụ hưởng",
                        "Tên ngân hàng thụ hưởng",
                        "gửi ảnh");
        UnderstandRequest next = new UnderstandRequestMapper().map("next", text("500k"), value);
        assertThat(next.taskState().lastQuestion().askedFields())
                .containsExactlyInAnyOrder("bank", "account_no", "amount");
    }

    @Test
    void sourceRemovedAfterValidationCannotLeaveTheDraftReadyOrCrashTheFormEdit() throws Exception {
        TransferDraftState original = ready();
        Fixtures unavailable =
                new Fixtures("legacy") {
                    @Override
                    public List<FundingAccountOption> accounts(String owner) {
                        return List.of();
                    }
                };
        DraftChanges changes =
                new DraftChanges()
                        .bankCode(null)
                        .accountNo(null)
                        .amount(600000L)
                        .reference(null)
                        .sourceAccountRef("source-demo")
                        .phoneNumber(null);
        TransferDraftState result =
                draft(
                        TestServices.transferProcessor(unavailable)
                                .edit("demo-alice", original, changes));
        assertThat(result.sourceAccount()).isNull();
        assertThat(result.progress().missingFields()).contains("source_account");
        assertThat(result.status()).isEqualTo("PENDING_INPUT");
        assertThat(original.sourceAccount()).isNotNull();
    }

    @Test
    void lookupQuestionAndNextAiContextUseTheSameMissingFieldPriority() throws Exception {
        MessageRequest input = text("VCB STK 9999999999");
        ProcessedTurn result =
                processor.process(
                        "demo-alice",
                        input,
                        null,
                        ai(
                                "new",
                                Map.of(
                                        "bank", List.of(candidate("VCB", "VCB")),
                                        "account_no",
                                                List.of(candidate("9999999999", "9999999999")))));
        assertThat(result.text()).contains("Chưa tra được tên người nhận");
        assertThat(result.draft().progress().missingFields())
                .containsExactly("beneficiary_name", "amount");
        UnderstandRequest context =
                new UnderstandRequestMapper().map("next", text("500k"), result.draft());
        assertThat(context.taskState().lastQuestion().askedFields())
                .containsExactly("beneficiary_name");
        assertThat(context.taskState().lastQuestion().text()).isEqualTo(result.text());
    }

    private MessageRequest text(String value) {
        return new MessageRequest("client", MessageRequest.TypeEnum.TEXT)
                .text(value)
                .language("vi")
                .image(null);
    }

    private MessageRequest image(String caption) {
        return new MessageRequest("client", MessageRequest.TypeEnum.IMAGE)
                .text(caption)
                .language("vi")
                .image(
                        new ImageInput(
                                ImageInput.MediaTypeEnum.fromValue("image/png"), "test-image"));
    }

    private Map<String, Object> candidate(Object value, String evidence) {
        return candidate(value, evidence, "text");
    }

    private Map<String, Object> candidate(Object value, String evidence, String from) {
        return Map.of("value", value, "evidence", evidence, "from", from);
    }

    private UnderstandResponse ai(String relation, Map<String, Object> fields) throws Exception {
        return ai(relation, fields, null);
    }

    private UnderstandResponse ai(
            String relation, Map<String, Object> fields, Map<String, Object> image)
            throws Exception {
        LinkedHashMap<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("schema_version", 1);
        response.put("request_id", "request");
        response.put("intent", "transfer.domestic");
        response.put("relation", relation);
        response.put("change_type", "fill");
        response.put("language", "vi");
        response.put("fields", fields);
        // These fixtures model the upstream directory result as well as extracted fields.
        List<Map<String, Object>> bankCandidates = (List<Map<String, Object>>) fields.get("bank");
        List<Map<String, Object>> accountCandidates =
                (List<Map<String, Object>>) fields.get("account_no");
        Map<String, Object> qr =
                image == null ? null : (Map<String, Object>) image.get("qr_transfer");
        String code =
                qr != null
                        ? (String) qr.get("bank_bin")
                        : bankCandidates == null
                                ? null
                                : fixtures.bankCode(
                                        (String) bankCandidates.getFirst().get("value"));
        String account =
                qr != null
                        ? (String) qr.get("account_no")
                        : accountCandidates == null
                                ? null
                                : (String) accountCandidates.getFirst().get("value");
        if (code != null && account != null) {
            response.put(
                    "bank_resolutions",
                    List.of(Map.of("bankCode", code, "status", "resolved", "account_no", account)));
        }
        response.put("meta", Map.of("prompt_version", "test.compact"));
        if (image != null) {
            response.put("image", image);
        }
        return json.readValue(json.writeValueAsString(response), UnderstandResponse.class);
    }

    private TransferDraftState draft(ProcessedTurn result) {
        return (TransferDraftState) result.draft();
    }

    private TransferDraftState ready() throws Exception {
        return draft(
                processor.process(
                        "demo-alice",
                        text("VCB STK 0123456789 500k"),
                        null,
                        ai(
                                "new",
                                Map.of(
                                        "bank",
                                        List.of(candidate("VCB", "VCB")),
                                        "account_no",
                                        List.of(candidate("0123456789", "0123456789")),
                                        "amount",
                                        List.of(candidate(500000, "500k"))))));
    }

    @Test
    void usesAiAccountWithoutRecheckingItsEvidence() throws Exception {
        for (List<String> sample :
                List.of(
                        List.of("123456789", "123456789", "0123456789"),
                        List.of("123456789", "0123456789", "0123456789"),
                        List.of("0123456789", "0123456789", "01234567890"),
                        List.of("0123456789", "0123456789", "X0123456789"),
                        List.of("0888309634187", "0888309634187", "V0888309634187"))) {
            TransferDraftState rejected =
                    draft(
                            processor.process(
                                    "demo-empty",
                                    text("VCB STK " + sample.get(2)),
                                    null,
                                    ai(
                                            "new",
                                            Map.of(
                                                    "bank",
                                                    List.of(candidate("VCB", "VCB")),
                                                    "account_no",
                                                    List.of(
                                                            candidate(
                                                                    sample.get(0),
                                                                    sample.get(1)))))));
            assertThat(rejected.account()).as(sample.toString()).isEqualTo(sample.get(0));
        }
        TransferDraftState grouped =
                draft(
                        processor.process(
                                "demo-empty",
                                text("VCB STK 0123-456789 500k"),
                                null,
                                ai(
                                        "new",
                                        Map.of(
                                                "bank",
                                                List.of(candidate("VCB", "VCB")),
                                                "account_no",
                                                List.of(candidate("0123456789", "0123-456789")),
                                                "amount",
                                                List.of(candidate(500000, "500k"))))));
        assertThat(grouped.account()).isEqualTo("0123456789");
        assertThat(grouped.beneficiaryName()).isEqualTo("NGUYEN THI LAN");
        assertThat(grouped.status()).isEqualTo("PENDING_CONFIRM");
    }

    @Test
    void uniqueSavedRecipientThenAmountCompletesTheSameDraftWithoutMutatingThePriorSnapshot()
            throws Exception {
        ProcessedTurn first =
                processor.process(
                        "demo-alice",
                        text("Chuyển mẹ tiền chợ"),
                        null,
                        ai("new", Map.of("reference", List.of(candidate("tiền chợ", "tiền chợ")))));
        TransferDraftState initial = draft(first);
        assertThat(initial.bankCode()).isEqualTo("970436");
        assertThat(initial.account()).isEqualTo("0123456789");
        assertThat(initial.beneficiaryName()).isEqualTo("NGUYEN THI LAN");
        assertThat(initial.amount()).isNull();
        assertThat(initial.progress().missingFields()).containsExactly("amount");
        assertThat(initial.reference()).isEqualTo("tien cho");
        assertThat(first.text()).isNotBlank();

        ProcessedTurn second =
                processor.process(
                        "demo-alice",
                        text("500k"),
                        initial,
                        ai("continue", Map.of("amount", List.of(candidate(500000, "500k")))));
        TransferDraftState complete = draft(second);
        assertThat(complete.draftId()).isEqualTo(initial.draftId());
        assertThat(complete.amount()).isEqualTo(500000);
        assertThat(complete.status()).isEqualTo("PENDING_CONFIRM");
        assertThat(complete.progress().missingFields()).isEmpty();
        assertThat(second.text()).isNotBlank();
        assertThat(initial.amount()).isNull();
        assertThat(initial.status()).isEqualTo("PENDING_INPUT");
    }

    @Test
    void absentOrDuplicateRecipientsStayMissingUntilAnExplicitDestinationIsVerified()
            throws Exception {
        for (String owner : List.of("demo-empty", "demo-duplicate")) {
            ProcessedTurn result =
                    processor.process(
                            owner,
                            text("Chuyển mẹ 500k"),
                            null,
                            ai("new", Map.of("amount", List.of(candidate(500000, "500k")))));
            TransferDraftState initial = draft(result);
            assertThat(initial.bank()).isNull();
            assertThat(initial.account()).isNull();
            assertThat(initial.amount()).isEqualTo(500000);
            assertThat(initial.progress().missingFields()).containsExactly("bank", "account_no");
            assertThat(result.text()).isNotBlank();
            TransferDraftState complete =
                    draft(
                            processor.process(
                                    owner,
                                    text("VCB STK 0123456789"),
                                    initial,
                                    ai(
                                            "continue",
                                            Map.of(
                                                    "bank",
                                                    List.of(candidate("VCB", "VCB")),
                                                    "account_no",
                                                    List.of(
                                                            candidate(
                                                                    "0123456789",
                                                                    "0123456789"))))));
            assertThat(complete.draftId()).isEqualTo(initial.draftId());
            assertThat(complete.status()).isEqualTo("PENDING_CONFIRM");
        }
    }

    @Test
    void usesAiValuesButStillRequiresOfficialNameInquiry() throws Exception {
        TransferDraftState fabricated =
                draft(
                        processor.process(
                                "demo-empty",
                                text("VCB STK 0123456789 500k"),
                                null,
                                ai(
                                        "new",
                                        Map.of(
                                                "bank",
                                                List.of(candidate("MB", "VCB")),
                                                "account_no",
                                                List.of(candidate("0000123456", "0123456789")),
                                                "amount",
                                                List.of(candidate(999999, "500k"))))));
        assertThat(fabricated.bank().code()).isEqualTo("970422");
        assertThat(fabricated.account()).isEqualTo("0000123456");
        assertThat(fabricated.amount()).isEqualTo(999999L);
        TransferDraftState unknown =
                draft(
                        processor.process(
                                "demo-empty",
                                text("VCB STK 0000000000 500k"),
                                null,
                                ai(
                                        "new",
                                        Map.of(
                                                "bank",
                                                List.of(candidate("VCB", "VCB")),
                                                "account_no",
                                                List.of(candidate("0000000000", "0000000000")),
                                                "amount",
                                                List.of(candidate(500000, "500k"))))));
        assertThat(unknown.account()).isEqualTo("0000000000");
        assertThat(unknown.beneficiaryName()).isNull();
        assertThat(unknown.progress().missingFields()).containsExactly("beneficiary_name");
        assertThat(unknown.status()).isEqualTo("PENDING_INPUT");
    }

    @Test
    void distinctVerifiedAmountsClearTheFieldAndAskForInputWhileDuplicateValuesAreAccepted()
            throws Exception {
        TransferDraftState original = ready();
        ProcessedTurn ambiguous =
                processor.process(
                        "demo-alice",
                        text("500k hoặc 600k"),
                        original,
                        ai(
                                "continue",
                                Map.of(
                                        "amount",
                                        List.of(
                                                candidate(500000, "500k"),
                                                candidate(600000, "600k")))));
        assertThat(draft(ambiguous).amount()).isNull();
        assertThat(draft(ambiguous).progress().missingFields()).containsExactly("amount");
        assertThat(draft(ambiguous).status()).isEqualTo("PENDING_INPUT");
        assertThat(ambiguous.text()).isNotBlank();
        assertThat(original.amount()).isEqualTo(500000);
        TransferDraftState repeated =
                draft(
                        processor.process(
                                "demo-alice",
                                text("500k"),
                                original,
                                ai(
                                        "continue",
                                        Map.of(
                                                "amount",
                                                List.of(
                                                        candidate(500000, "500k"),
                                                        candidate(500000, "500k"))))));
        assertThat(repeated.amount()).isEqualTo(500000);
        assertThat(repeated.status()).isEqualTo("PENDING_CONFIRM");
    }

    @Test
    void azureQrFieldsCreateTheDraftAndMissingQrAmountCanUseEvidencedCaption() throws Exception {
        Map<String, Object> qr =
                Map.<String, Object>of(
                        "bank_bin",
                        "970436",
                        "account_no",
                        "0123456789",
                        "amount",
                        500000,
                        "reference",
                        "tiền chợ");
        TransferDraftState complete =
                draft(
                        processor.process(
                                "demo-alice",
                                image(null),
                                null,
                                ai(
                                        "new",
                                        Map.of(),
                                        Map.of(
                                                "status",
                                                "OK",
                                                "qr_status",
                                                "qr_decoded",
                                                "qr_transfer",
                                                qr))));
        assertThat(complete.account()).isEqualTo("0123456789");
        assertThat(complete.amount()).isEqualTo(500000);
        assertThat(complete.beneficiaryName()).isEqualTo("NGUYEN THI LAN");
        assertThat(complete.reference()).isEqualTo("tien cho");
        assertThat(complete.status()).isEqualTo("PENDING_CONFIRM");
        Map<String, Object> noAmount =
                Map.<String, Object>of("bank_bin", "970436", "account_no", "0123456789");
        TransferDraftState supplied =
                draft(
                        processor.process(
                                "demo-alice",
                                image("500k"),
                                null,
                                ai(
                                        "new",
                                        Map.of("amount", List.of(candidate(500000, "500k"))),
                                        Map.of(
                                                "status",
                                                "OK",
                                                "qr_status",
                                                "qr_decoded",
                                                "qr_transfer",
                                                noAmount))));
        assertThat(supplied.amount()).isEqualTo(500000);
        assertThat(supplied.status()).isEqualTo("PENDING_CONFIRM");
    }

    @Test
    void imageProcessorUsesExtractedValuesWithoutRecheckingOcr() throws Exception {
        Map<String, Object> fields =
                Map.<String, Object>of(
                        "bank",
                        List.of(candidate("VCB", "VCB", "image")),
                        "account_no",
                        List.of(candidate("0123456789", "0123456789", "image")),
                        "amount",
                        List.of(candidate(500000, "500k", "image")));
        TransferDraftState complete =
                draft(
                        processor.process(
                                "demo-alice",
                                image(null),
                                null,
                                ai(
                                        "new",
                                        fields,
                                        Map.of(
                                                "status",
                                                "OK",
                                                "description",
                                                "VCB STK 0123456789 500k",
                                                "qr_status",
                                                "no_qr"))));
        assertThat(complete.status()).isEqualTo("PENDING_CONFIRM");
        TransferDraftState unreadable =
                draft(
                        processor.process(
                                "demo-empty",
                                image(null),
                                null,
                                ai(
                                        "new",
                                        fields,
                                        Map.of(
                                                "status",
                                                "ERROR",
                                                "description",
                                                "VCB STK 0123456789 500k"))));
        assertThat(unreadable.bank().code()).isEqualTo("970436");
        assertThat(unreadable.account()).isEqualTo("0123456789");
        assertThat(unreadable.amount()).isEqualTo(500000L);
        assertThat(unreadable.status()).isEqualTo("PENDING_CONFIRM");
    }

    @Test
    void typedFormEditUsesOfficialLookupAndEnforcesTheCurrentTaskAndVersion() throws Exception {
        TransferDraftState original = ready();
        DraftChanges changes =
                new DraftChanges()
                        .bankCode("MB")
                        .accountNo("0000123456")
                        .amount(600000L)
                        .reference("tiền nhà")
                        .sourceAccountRef("source-reserve")
                        .phoneNumber(null);
        TransferDraftState changed = draft(processor.edit("demo-alice", original, changes));
        assertThat(changed.draftId()).isEqualTo(original.draftId());
        assertThat(changed.bankCode()).isEqualTo("970422");
        assertThat(changed.account()).isEqualTo("0000123456");
        assertThat(changed.beneficiaryName()).isEqualTo("TRAN THI MAI");
        assertThat(changed.amount()).isEqualTo(600000);
        assertThat(changed.reference()).isEqualTo("tien nha");
        assertThat(changed.sourceAccount().ref()).isEqualTo("source-reserve");
        assertThat(original.account()).isEqualTo("0123456789");
        DraftChanges wrongTask =
                new DraftChanges()
                        .bankCode(null)
                        .accountNo(null)
                        .amount(null)
                        .reference(null)
                        .sourceAccountRef(null)
                        .phoneNumber("0981234567");
        assertThatThrownBy(() -> processor.edit("demo-alice", original, wrongTask))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void completeFormsRemainUnreadyWhenMinimumBalanceOrLimitsRejectTheAmount() throws Exception {
        for (long amount : List.of(1000L, 30000000L, 60000000L)) {
            String money = Long.toString(amount);
            ProcessedTurn result =
                    processor.process(
                            "demo-alice",
                            text("VCB STK 0123456789 " + money),
                            null,
                            ai(
                                    "new",
                                    Map.of(
                                            "bank",
                                            List.of(candidate("VCB", "VCB")),
                                            "account_no",
                                            List.of(candidate("0123456789", "0123456789")),
                                            "amount",
                                            List.of(candidate(amount, money)))));
            assertThat(draft(result).progress().missingFields()).as(money).isEmpty();
            assertThat(draft(result).status()).as(money).isEqualTo("PENDING_INPUT");
            assertThat(result.text()).isNotBlank();
        }
        Fixtures reserveFirst =
                new Fixtures("legacy") {
                    @Override
                    public List<FundingAccountOption> accounts(String owner) {
                        return List.of(
                                new FundingAccountOption("source-reserve", "Reserve", 200000000));
                    }
                };
        ProcessedTurn dailyLimit =
                TestServices.transferProcessor(reserveFirst)
                        .process(
                                "demo-bob",
                                text("VCB STK 0123456789 30tr"),
                                null,
                                ai(
                                        "new",
                                        Map.of(
                                                "bank",
                                                List.of(candidate("VCB", "VCB")),
                                                "account_no",
                                                List.of(candidate("0123456789", "0123456789")),
                                                "amount",
                                                List.of(candidate(30000000, "30tr")))));
        assertThat(draft(dailyLimit).progress().missingFields()).isEmpty();
        assertThat(draft(dailyLimit).status()).isEqualTo("PENDING_INPUT");
    }

    @Test
    void duplicateSavedRecipientsReturnChoicesWithoutInventingAnOfficialName() throws Exception {
        ProcessedTurn result =
                processor.process(
                        "demo-duplicate",
                        text("Chuyen me 500k"),
                        null,
                        ai("new", Map.of("amount", List.of(candidate(500000, "500k")))));
        JsonNode wire = json.valueToTree(ChatMapper.draft(result.draft()));
        assertThat(wire.path("beneficiaryOptions").size()).isEqualTo(2);
        assertThat(wire.path("beneficiaryName").isNull()).isTrue();
        assertThat(wire.path("amount").asLong()).isEqualTo(500000);
        assertThat(wire.path("status").asString()).isEqualTo("PENDING_INPUT");
    }

    @Test
    void choicesAreOwnerScopedAndOfficialNameIsLookedUpOnlyAfterSelection() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        Fixtures data =
                new Fixtures("legacy") {
                    @Override
                    public Recipient lookup(String bank, String account) {
                        calls.incrementAndGet();
                        return super.lookup(bank, account);
                    }
                };
        TransferProcessor p = TestServices.transferProcessor(data);
        TransferDraftState pending =
                draft(
                        p.process(
                                "demo-alice",
                                text("Chuyen 500k"),
                                null,
                                ai("new", Map.of("amount", List.of(candidate(500000, "500k"))))));
        assertThat(pending.beneficiaryOptions()).hasSize(1);
        assertThat(calls).hasValue(0);
        assertThat(pending.beneficiaryName()).isNull();
        BeneficiaryOption selected = pending.beneficiaryOptions().getFirst();
        TransferDraftState ready =
                draft(
                        p.edit(
                                "demo-alice",
                                pending,
                                new DraftChanges()
                                        .bankCode(selected.getBankCode())
                                        .accountNo(selected.getAccountNo())
                                        .amount(null)
                                        .reference(null)
                                        .sourceAccountRef(null)
                                        .phoneNumber(null)));
        assertThat(calls).hasValue(1);
        assertThat(ready.beneficiaryName()).isEqualTo("NGUYEN THI LAN");
        assertThat(ready.beneficiaryOptions()).isEmpty();
        assertThat(ready.status()).isEqualTo("PENDING_CONFIRM");
        TransferDraftState empty =
                draft(
                        p.process(
                                "demo-empty",
                                text("Chuyen 500k"),
                                null,
                                ai("new", Map.of("amount", List.of(candidate(500000, "500k"))))));
        assertThat(empty.beneficiaryOptions()).isEmpty();
        String request =
                json.writeValueAsString(
                        new UnderstandRequestMapper().map("next", text("hello"), pending));
        assertThat(request).doesNotContain("beneficiaryOptions", "displayName", "0123456789");
    }
}
