package vn.sacompay.chat.transfer;

import static org.assertj.core.api.Assertions.*;

import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import vn.sacompay.chat.ai.dto.UnderstandResponse;
import vn.sacompay.chat.ai.UnderstandRequestMapper;
import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.application.ProcessedTurn;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.model.SourceAccountOption;
import vn.sacompay.chat.support.*;

import java.util.*;

class TransferProcessorTest {
    private final ObjectMapper json = new ObjectMapper();
    private final Fixtures fixtures = new Fixtures("legacy");
    private final TransferProcessor processor = new TransferProcessor(fixtures);

    @Test
    void sourceRemovedAfterValidationCannotLeaveTheDraftReadyOrCrashTheFormEdit() throws Exception {
        var original = ready();
        var unavailable =
                new Fixtures("legacy") {
                    @Override
                    public List<SourceAccountOption> sources(String owner) {
                        return List.of();
                    }
                };
        var changes = new DraftChanges(null, null, 600000L, null, "source-demo", null);
        var result =
                draft(
                        new TransferProcessor(unavailable)
                                .process("demo-alice", edit(original, changes), original, null));
        assertThat(result.sourceAccount()).isNull();
        assertThat(result.progress().missingFields()).contains("source_account");
        assertThat(result.status()).isEqualTo("PENDING_INPUT");
        assertThat(original.sourceAccount()).isNotNull();
    }

    @Test
    void lookupQuestionAndNextAiContextUseTheSameMissingFieldPriority() throws Exception {
        var input = text("VCB STK 9999999999");
        var result =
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
        var context = new UnderstandRequestMapper().map("next", text("500k"), result.draft());
        assertThat(context.taskState().lastQuestion().askedFields())
                .containsExactly("beneficiary_name");
        assertThat(context.taskState().lastQuestion().text()).isEqualTo(result.text());
    }

    private MessageRequest text(String value) {
        return new MessageRequest("client", MessageType.TEXT, value, "vi", null, null);
    }

    private MessageRequest image(String caption) {
        return new MessageRequest(
                "client",
                MessageType.IMAGE,
                caption,
                "vi",
                new ImageInput("image/png", "test-image"),
                null);
    }

    private MessageRequest edit(TransferDraft draft, DraftChanges changes) {
        return new MessageRequest(
                "client",
                MessageType.ACTION,
                null,
                "vi",
                null,
                new ActionInput(null, draft.draftId(), draft.version(), changes));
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
        var response = new LinkedHashMap<String, Object>();
        response.put("schema_version", 1);
        response.put("request_id", "request");
        response.put("intent", "transfer.domestic");
        response.put("relation", relation);
        response.put("change_type", "fill");
        response.put("language", "vi");
        response.put("fields", fields);
        response.put("meta", Map.of("prompt_version", "test.compact"));
        if (image != null) response.put("image", image);
        return json.readValue(json.writeValueAsString(response), UnderstandResponse.class);
    }

    private TransferDraft draft(ProcessedTurn result) {
        return (TransferDraft) result.draft();
    }

    private TransferDraft ready() throws Exception {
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
    void accountEvidenceMustMatchTheCompleteIdentifierIncludingLeadingZeroAndVirtualPrefix()
            throws Exception {
        for (var sample :
                List.of(
                        List.of("123456789", "123456789", "0123456789"),
                        List.of("123456789", "0123456789", "0123456789"),
                        List.of("0123456789", "0123456789", "01234567890"),
                        List.of("0123456789", "0123456789", "X0123456789"),
                        List.of("0888309634187", "0888309634187", "V0888309634187"))) {
            var rejected =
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
            assertThat(rejected.account()).as(sample.toString()).isNull();
        }
        var grouped =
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
        var first =
                processor.process(
                        "demo-alice",
                        text("Chuyển mẹ tiền chợ"),
                        null,
                        ai("new", Map.of("reference", List.of(candidate("tiền chợ", "tiền chợ")))));
        var initial = draft(first);
        assertThat(initial.bankCode()).isEqualTo("970436");
        assertThat(initial.account()).isEqualTo("0123456789");
        assertThat(initial.beneficiaryName()).isEqualTo("NGUYEN THI LAN");
        assertThat(initial.amount()).isNull();
        assertThat(initial.progress().missingFields()).containsExactly("amount");
        assertThat(initial.reference()).isEqualTo("tien cho");
        assertThat(first.text()).isNotBlank();

        var second =
                processor.process(
                        "demo-alice",
                        text("500k"),
                        initial,
                        ai("continue", Map.of("amount", List.of(candidate(500000, "500k")))));
        var complete = draft(second);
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
            var result =
                    processor.process(
                            owner,
                            text("Chuyển mẹ 500k"),
                            null,
                            ai("new", Map.of("amount", List.of(candidate(500000, "500k")))));
            var initial = draft(result);
            assertThat(initial.bank()).isNull();
            assertThat(initial.account()).isNull();
            assertThat(initial.amount()).isEqualTo(500000);
            assertThat(initial.progress().missingFields()).containsExactly("bank", "account_no");
            assertThat(result.text()).isNotBlank();
            var complete =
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
    void fabricatedEvidenceAndUnknownLookupNeverProduceAReadyTransfer() throws Exception {
        var fabricated =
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
        assertThat(fabricated.bank()).isNull();
        assertThat(fabricated.account()).isNull();
        assertThat(fabricated.amount()).isNull();
        var unknown =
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
        var original = ready();
        var ambiguous =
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
        var repeated =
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
        var qr =
                Map.<String, Object>of(
                        "bank_bin",
                        "970436",
                        "account_no",
                        "0123456789",
                        "amount",
                        500000,
                        "reference",
                        "tiền chợ");
        var complete =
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
        var noAmount = Map.<String, Object>of("bank_bin", "970436", "account_no", "0123456789");
        var supplied =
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
    void ordinaryImageRequiresCandidatesToMatchSuccessfulOcrEvidence() throws Exception {
        var fields =
                Map.<String, Object>of(
                        "bank",
                        List.of(candidate("VCB", "VCB", "image")),
                        "account_no",
                        List.of(candidate("0123456789", "0123456789", "image")),
                        "amount",
                        List.of(candidate(500000, "500k", "image")));
        var complete =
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
        var unreadable =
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
        assertThat(unreadable.bank()).isNull();
        assertThat(unreadable.account()).isNull();
        assertThat(unreadable.amount()).isNull();
        assertThat(unreadable.status()).isEqualTo("PENDING_INPUT");
    }

    @Test
    void typedFormEditUsesOfficialLookupAndEnforcesTheCurrentTaskAndVersion() throws Exception {
        var original = ready();
        var changes =
                new DraftChanges("MB", "0000123456", 600000L, "tiền nhà", "source-reserve", null);
        var changed =
                draft(processor.process("demo-alice", edit(original, changes), original, null));
        assertThat(changed.draftId()).isEqualTo(original.draftId());
        assertThat(changed.bankCode()).isEqualTo("970422");
        assertThat(changed.account()).isEqualTo("0000123456");
        assertThat(changed.beneficiaryName()).isEqualTo("TRAN THI MAI");
        assertThat(changed.amount()).isEqualTo(600000);
        assertThat(changed.reference()).isEqualTo("tien nha");
        assertThat(changed.sourceAccount().ref()).isEqualTo("source-reserve");
        assertThat(original.account()).isEqualTo("0123456789");
        var stale =
                new MessageRequest(
                        "client",
                        MessageType.ACTION,
                        null,
                        "vi",
                        null,
                        new ActionInput(null, original.draftId(), 999, changes));
        assertThatThrownBy(() -> processor.process("demo-alice", stale, original, null))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        error -> assertThat(error.code).isEqualTo("STALE_DRAFT"));
        var wrongTask = new DraftChanges(null, null, null, null, null, "0981234567");
        assertThatThrownBy(
                        () ->
                                processor.process(
                                        "demo-alice", edit(original, wrongTask), original, null))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void completeFormsRemainUnreadyWhenMinimumBalanceOrLimitsRejectTheAmount() throws Exception {
        for (long amount : List.of(1000L, 30000000L, 60000000L)) {
            String money = Long.toString(amount);
            var result =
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
        var reserveFirst =
                new Fixtures("legacy") {
                    @Override
                    public List<SourceAccountOption> sources(String owner) {
                        return List.of(
                                new SourceAccountOption("source-reserve", "Reserve", 200000000));
                    }
                };
        var dailyLimit =
                new TransferProcessor(reserveFirst)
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
}
