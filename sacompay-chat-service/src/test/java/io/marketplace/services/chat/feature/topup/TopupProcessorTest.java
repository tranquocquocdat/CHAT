package io.marketplace.services.chat.feature.topup;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.TestServices;
import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.client.banking.mock.Fixtures;
import io.marketplace.services.chat.client.banking.response.FundingAccountOption;
import io.marketplace.services.chat.client.banking.response.MobileProvider;
import io.marketplace.services.chat.client.banking.response.TopupCatalog;
import io.marketplace.services.chat.client.banking.response.TopupLimits;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.feature.shared.ProcessedTurn;
import io.marketplace.services.chat.mapper.ChatMapper;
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
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

class TopupProcessorTest {
    @BeforeEach
    void useVietnamese() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("vi"));
    }

    @Test
    void missingOrInvalidPhoneDoesNotTriggerOperatorLookup() throws Exception {
        AtomicInteger lookups = new AtomicInteger();
        Fixtures banking =
                new Fixtures("sacompay") {
                    @Override
                    public MobileProvider mobileProvider(String phone) {
                        lookups.incrementAndGet();
                        return null;
                    }
                };
        TopupProcessor topups = TestServices.topupProcessor(banking);
        for (String phone : List.of("", "098-not-a-number")) {
            LinkedHashMap<String, Object> fields = new LinkedHashMap<String, Object>();
            fields.put("amount", List.of(candidate(50000, "50k")));
            if (!phone.isEmpty()) {
                fields.put("phone_number", List.of(candidate(phone, phone)));
            }
            TopupDraftState result =
                    draft(topups.process("demo-alice", text("Nạp 50k"), null, ai(fields)));
            assertThat(result.progress().missingFields()).containsExactly("phone_number");
        }
        assertThat(lookups.get()).as("operator lookups without a valid phone").isZero();
    }

    @Test
    void businessOperatorIsAuthoritativeForAPortedNumber() throws Exception {
        Fixtures banking =
                new Fixtures("sacompay") {
                    @Override
                    public MobileProvider mobileProvider(String phone) {
                        return "0981234567".equals(phone)
                                ? new MobileProvider("VINAPHONE", "VinaPhone")
                                : null;
                    }
                };
        TopupProcessor topups = TestServices.topupProcessor(banking);
        TopupDraftState result =
                draft(
                        topups.process(
                                "demo-alice", text("Nạp 50k cho 0981234567"), null, readyAi()));
        assertThat(result.phoneNumber()).isEqualTo("0981234567");
        assertThat(result.providerCode()).isEqualTo("VINAPHONE");
        assertThat(result.providerName()).isEqualTo("VinaPhone");
        assertThat(result.status()).isEqualTo("PENDING_CONFIRM");
    }

    @Test
    void unknownBusinessOperatorClearsThePreviousProviderWithoutPrefixFallback() throws Exception {
        Fixtures banking =
                new Fixtures("sacompay") {
                    @Override
                    public MobileProvider mobileProvider(String phone) {
                        return null;
                    }
                };
        TopupProcessor topups = TestServices.topupProcessor(banking);
        TopupDraftState result =
                draft(
                        topups.edit(
                                "demo-alice",
                                ready(),
                                new DraftChanges().phoneNumber("0912345678")));
        assertThat(result.phoneNumber()).isEqualTo("0912345678");
        assertThat(result.providerCode()).isNull();
        assertThat(result.providerName()).isNull();
        assertThat(result.progress().missingFields()).containsExactly("provider_code");
        assertThat(result.status()).isEqualTo("PENDING_INPUT");
    }

    @Test
    void vietnamobile052ProducesACompleteTopupDraft() throws Exception {
        TopupDraftState result =
                draft(
                        processor.process(
                                "demo-alice",
                                text("Nạp 50k cho 0521234567"),
                                null,
                                ai(
                                        Map.of(
                                                "phone_number",
                                                List.of(candidate("0521234567", "0521234567")),
                                                "amount",
                                                List.of(candidate(50000, "50k"))))));
        assertThat(result.phoneNumber()).isEqualTo("0521234567");
        assertThat(result.providerCode()).isEqualTo("VIETNAMOBILE");
        assertThat(result.providerName()).isEqualTo("Vietnamobile");
        assertThat(result.status()).isEqualTo("PENDING_CONFIRM");
    }

    @Test
    void typedEditResolvesCarrierAndDenominationWithoutAnAiResponse() throws Exception {
        TopupDraftState previous = ready();
        ProcessedTurn result =
                processor.edit(
                        "demo-alice",
                        previous,
                        new DraftChanges()
                                .bankCode(null)
                                .accountNo(null)
                                .amount(100000L)
                                .reference(null)
                                .sourceAccountRef(null)
                                .phoneNumber("0912345678"));
        assertThat(draft(result).draftId()).isEqualTo(previous.draftId());
        assertThat(draft(result).phoneNumber()).isEqualTo("0912345678");
        assertThat(draft(result).providerCode()).isEqualTo("VINAPHONE");
        assertThat(draft(result).totalAmount()).isEqualTo(100000);
        assertThat(draft(result).status()).isEqualTo("PENDING_CONFIRM");
        assertThat(previous.amount()).isEqualTo(50000);
        assertThatThrownBy(
                        () ->
                                processor.edit(
                                        "demo-alice",
                                        previous,
                                        new DraftChanges()
                                                .bankCode("970436")
                                                .accountNo(null)
                                                .amount(null)
                                                .reference(null)
                                                .sourceAccountRef(null)
                                                .phoneNumber(null)))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void missingPhoneAndAmountReturnsOneCompleteExplanation() throws Exception {
        ProcessedTurn result =
                processor.process("demo-alice", text("Nạp tiền điện thoại"), null, ai(Map.of()));
        assertThat(result.text())
                .contains(
                        "Sami cần thêm thông tin:",
                        "- Số điện thoại",
                        "- Mệnh giá (VND)",
                        "gửi ảnh");
        assertThat(draft(result).progress().missingFields())
                .containsExactly("phone_number", "amount");
        assertThat(draft(result).amount()).isNull();
    }

    @Test
    void knownPhoneAsksForAnExplicitDenominationWithoutApplyingDefault() throws Exception {
        ProcessedTurn result =
                processor.process(
                        "demo-alice",
                        text("Nạp cho 0981234567"),
                        null,
                        ai(Map.of("phone_number", List.of(candidate("0981234567", "0981234567")))));
        assertThat(result.text())
                .contains("Sami đã nhận thông tin số điện thoại", "mệnh giá (VND)");
        assertThat(draft(result).amount()).isNull();
        assertThat(draft(result).status()).isEqualTo("PENDING_INPUT");
    }

    @Test
    void staleSourceRefIsClearedWhenExternalServiceNoLongerReturnsIt() throws Exception {
        TopupDraftState original = ready();
        Fixtures unavailable =
                new Fixtures("sacompay") {
                    @Override
                    public List<FundingAccountOption> accounts(String owner) {
                        return List.of();
                    }
                };
        DraftChanges changes =
                new DraftChanges()
                        .bankCode(null)
                        .accountNo(null)
                        .amount(100000L)
                        .reference(null)
                        .sourceAccountRef("source-demo")
                        .phoneNumber(null);
        TopupDraftState result =
                draft(
                        TestServices.topupProcessor(unavailable)
                                .edit("demo-alice", original, changes));
        assertThat(result.sourceAccount()).isNull();
        assertThat(result.progress().missingFields()).contains("source_account");
        assertThat(result.status()).isEqualTo("PENDING_INPUT");
    }

    private final ObjectMapper json = new ObjectMapper();
    private final TopupProcessor processor = TestServices.topupProcessor(new Fixtures("sacompay"));

    private MessageRequest text(String value) {
        return new MessageRequest("client", MessageRequest.TypeEnum.TEXT)
                .text(value)
                .language("vi")
                .image(null);
    }

    private Map<String, Object> candidate(Object value, String evidence) {
        return candidate(value, evidence, "text");
    }

    private Map<String, Object> candidate(Object value, String evidence, String from) {
        return Map.of("value", value, "evidence", evidence, "from", from);
    }

    private UnderstandResponse ai(Map<String, Object> fields) throws Exception {
        return ai(fields, null);
    }

    private UnderstandResponse ai(Map<String, Object> fields, Map<String, Object> image)
            throws Exception {
        LinkedHashMap<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("schema_version", 1);
        response.put("request_id", "request");
        response.put("intent", "mobile.topup");
        response.put("relation", "continue");
        response.put("change_type", "fill");
        response.put("language", "vi");
        response.put("fields", fields);
        response.put("meta", Map.of("prompt_version", "test.compact"));
        if (image != null) {
            response.put("image", image);
        }
        return json.readValue(json.writeValueAsString(response), UnderstandResponse.class);
    }

    private TopupDraftState draft(ProcessedTurn result) {
        return (TopupDraftState) result.draft();
    }

    private UnderstandResponse readyAi() throws Exception {
        return ai(
                Map.of(
                        "phone_number",
                        List.of(candidate("0981234567", "0981234567")),
                        "amount",
                        List.of(candidate(50000, "50k"))));
    }

    private TopupDraftState ready() throws Exception {
        return draft(
                processor.process("demo-alice", text("Nạp 50k cho 0981234567"), null, readyAi()));
    }

    @Test
    void usesTheSingleAiAmountWithoutParsingTheSentenceAgain() throws Exception {
        String sentence = "Nạp 50k cho số 0981234567";
        TopupDraftState complete =
                draft(
                        processor.process(
                                "demo-alice",
                                text(sentence),
                                null,
                                ai(
                                        Map.of(
                                                "phone_number",
                                                List.of(candidate("0981234567", sentence)),
                                                "amount",
                                                List.of(candidate(50000, sentence))))));
        assertThat(complete.phoneNumber()).isEqualTo("0981234567");
        assertThat(complete.amount()).isEqualTo(50000);
        assertThat(complete.status()).isEqualTo("PENDING_CONFIRM");
        String alternatives = "Nạp 50k hoặc 100k cho số 0981234567";
        TopupDraftState ambiguous =
                draft(
                        processor.process(
                                "demo-alice",
                                text(alternatives),
                                null,
                                ai(
                                        Map.of(
                                                "phone_number",
                                                List.of(candidate("0981234567", alternatives)),
                                                "amount",
                                                List.of(candidate(50000, alternatives))))));
        assertThat(ambiguous.phoneNumber()).isEqualTo("0981234567");
        assertThat(ambiguous.amount()).isEqualTo(50000L);
        assertThat(ambiguous.progress().missingFields()).isEmpty();
    }

    @Test
    void fullSentenceKeepsLeadingZeroAndUsesTheDerivedProviderFeeAndTotal() throws Exception {
        ProcessedTurn result =
                processor.process("demo-alice", text("Nạp 50k cho 0981234567"), null, readyAi());
        TopupDraftState draft = draft(result);
        assertThat(draft.phoneNumber()).isEqualTo("0981234567");
        assertThat(draft.providerCode()).isEqualTo("VIETTEL");
        assertThat(draft.providerName()).isEqualTo("Viettel");
        assertThat(draft.amount()).isEqualTo(50000);
        assertThat(draft.fee()).isZero();
        assertThat(draft.totalAmount()).isEqualTo(50000);
        assertThat(draft.status()).isEqualTo("PENDING_CONFIRM");
        assertThat(draft.progress().missingFields()).isEmpty();
        assertThat(result.text()).isNotBlank();
        assertThat(json.writeValueAsString(draft)).doesNotContain("target_account", "target_bank");
    }

    @Test
    void supplementsTheSameDraftInEitherOrderWithoutMutatingEarlierSnapshots() throws Exception {
        TopupDraftState phoneFirst =
                draft(
                        processor.process(
                                "demo-alice",
                                text("Nạp cho 0981234567"),
                                null,
                                ai(
                                        Map.of(
                                                "phone_number",
                                                List.of(candidate("0981234567", "0981234567"))))));
        assertThat(phoneFirst.progress().missingFields()).containsExactly("amount");
        TopupDraftState amountLater =
                draft(
                        processor.process(
                                "demo-alice",
                                text("50k"),
                                phoneFirst,
                                ai(Map.of("amount", List.of(candidate(50000, "50k"))))));
        assertThat(amountLater.draftId()).isEqualTo(phoneFirst.draftId());
        assertThat(amountLater.status()).isEqualTo("PENDING_CONFIRM");
        assertThat(phoneFirst.amount()).isNull();

        TopupDraftState amountFirst =
                draft(
                        processor.process(
                                "demo-alice",
                                text("Nạp 50k"),
                                null,
                                ai(Map.of("amount", List.of(candidate(50000, "50k"))))));
        assertThat(amountFirst.progress().missingFields()).containsExactly("phone_number");
        TopupDraftState phoneLater =
                draft(
                        processor.process(
                                "demo-alice",
                                text("0981234567"),
                                amountFirst,
                                ai(
                                        Map.of(
                                                "phone_number",
                                                List.of(candidate("0981234567", "0981234567"))))));
        assertThat(phoneLater.draftId()).isEqualTo(amountFirst.draftId());
        assertThat(phoneLater.status()).isEqualTo("PENDING_CONFIRM");
        assertThat(amountFirst.phoneNumber()).isNull();
    }

    @Test
    void imageProcessorUsesExtractedTopupValues() throws Exception {
        MessageRequest input =
                new MessageRequest("client", MessageRequest.TypeEnum.IMAGE)
                        .text(null)
                        .language("vi")
                        .image(
                                new ImageInput(
                                        ImageInput.MediaTypeEnum.fromValue("image/png"),
                                        "test-image"));
        Map<String, Object> fields =
                Map.<String, Object>of(
                        "phone_number",
                        List.of(candidate("0981234567", "0981234567", "image")),
                        "amount",
                        List.of(candidate(50000, "50k", "image")));
        TopupDraftState complete =
                draft(
                        processor.process(
                                "demo-alice",
                                input,
                                null,
                                ai(
                                        fields,
                                        Map.of(
                                                "status",
                                                "OK",
                                                "description",
                                                "Nạp 50k cho 0981234567",
                                                "qr_status",
                                                "no_qr"))));
        assertThat(complete.phoneNumber()).isEqualTo("0981234567");
        assertThat(complete.amount()).isEqualTo(50000);
        assertThat(complete.status()).isEqualTo("PENDING_CONFIRM");
        TopupDraftState failed =
                draft(
                        processor.process(
                                "demo-alice",
                                input,
                                null,
                                ai(
                                        fields,
                                        Map.of(
                                                "status",
                                                "ERROR",
                                                "description",
                                                "Nạp 50k cho 0981234567"))));
        assertThat(failed.phoneNumber()).isEqualTo("0981234567");
        assertThat(failed.amount()).isEqualTo(50000L);
        assertThat(failed.status()).isEqualTo("PENDING_CONFIRM");
    }

    @Test
    void ambiguousValuesStayMissingAndUnsupportedAmountsAreNotRounded() throws Exception {
        TopupDraftState ambiguous =
                draft(
                        processor.process(
                                "demo-alice",
                                text("0981234567 hoặc 0912345678 50k"),
                                null,
                                ai(
                                        Map.of(
                                                "phone_number",
                                                List.of(
                                                        candidate("0981234567", "0981234567"),
                                                        candidate("0912345678", "0912345678")),
                                                "amount",
                                                List.of(candidate(50000, "50k"))))));
        assertThat(ambiguous.phoneNumber()).isNull();
        assertThat(ambiguous.amount()).isEqualTo(50000);
        assertThat(ambiguous.progress().missingFields()).containsExactly("phone_number");
        TopupDraftState fabricated =
                draft(
                        processor.process(
                                "demo-alice",
                                text("Nạp 50k"),
                                null,
                                ai(
                                        Map.of(
                                                "phone_number",
                                                List.of(candidate("0981234567", "0981234567")),
                                                "amount",
                                                List.of(candidate(500000, "500k"))))));
        assertThat(fabricated.phoneNumber()).isEqualTo("0981234567");
        assertThat(fabricated.amount()).isEqualTo(500000L);
        TopupDraftState unsupported =
                draft(
                        processor.process(
                                "demo-alice",
                                text("Nạp 70k cho 0981234567"),
                                null,
                                ai(
                                        Map.of(
                                                "phone_number",
                                                List.of(candidate("0981234567", "0981234567")),
                                                "amount",
                                                List.of(candidate(70000, "70k"))))));
        assertThat(unsupported.phoneNumber()).isEqualTo("0981234567");
        assertThat(unsupported.amount()).isNull();
        assertThat(unsupported.progress().missingFields()).containsExactly("amount");
        assertThat(unsupported.status()).isEqualTo("PENDING_INPUT");
    }

    @Test
    void formEditsRecalculateProviderAndTotalAndEnforceTaskAndVersion() throws Exception {
        TopupDraftState original = ready();
        DraftChanges changes =
                new DraftChanges()
                        .bankCode(null)
                        .accountNo(null)
                        .amount(100000L)
                        .reference(null)
                        .sourceAccountRef(null)
                        .phoneNumber("+84 91 234 5678");
        TopupDraftState changed = draft(processor.edit("demo-alice", original, changes));
        assertThat(changed.draftId()).isEqualTo(original.draftId());
        assertThat(changed.phoneNumber()).isEqualTo("0912345678");
        assertThat(changed.providerCode()).isEqualTo("VINAPHONE");
        assertThat(changed.amount()).isEqualTo(100000);
        assertThat(changed.totalAmount()).isEqualTo(100000);
        assertThat(original.phoneNumber()).isEqualTo("0981234567");
        assertThat(original.amount()).isEqualTo(50000);
        DraftChanges wrongTask =
                new DraftChanges()
                        .bankCode("VCB")
                        .accountNo(null)
                        .amount(null)
                        .reference(null)
                        .sourceAccountRef(null)
                        .phoneNumber(null);
        assertThatThrownBy(() -> processor.edit("demo-alice", original, wrongTask))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void verifiedFormsRemainUnreadyWhenBalanceDailyOrTransactionLimitsRejectThem()
            throws Exception {
        Fixtures lowBalance =
                new Fixtures("sacompay") {
                    @Override
                    public List<FundingAccountOption> accounts(String owner) {
                        return List.of(
                                new FundingAccountOption("source-demo", "Low balance", 20000));
                    }
                };
        Fixtures lowTransactionLimit =
                new Fixtures("sacompay") {
                    @Override
                    public TopupLimits topupLimits(String owner) {
                        return new TopupLimits(40000, 1000000);
                    }
                };
        for (Fixtures fixtures :
                List.of(lowBalance, lowTransactionLimit, new Fixtures("sacompay"))) {
            String owner =
                    fixtures == lowBalance || fixtures == lowTransactionLimit
                            ? "demo-alice"
                            : "demo-bob";
            ProcessedTurn result =
                    TestServices.topupProcessor(fixtures)
                            .process(owner, text("Nạp 50k cho 0981234567"), null, readyAi());
            assertThat(draft(result).amount()).isEqualTo(50000);
            assertThat(draft(result).progress().missingFields()).isEmpty();
            assertThat(draft(result).status()).isEqualTo("PENDING_INPUT");
            assertThat(result.text()).isNotBlank();
        }
    }

    @Test
    void feeComesFromCatalogAndUnsupportedPhoneProviderNeedsMoreInput() throws Exception {
        Fixtures feeFixtures =
                new Fixtures("sacompay") {
                    @Override
                    public TopupCatalog topupCatalog() {
                        return new TopupCatalog(List.of(50000L, 100000L), null, 1000);
                    }
                };
        TopupDraftState withFee =
                draft(
                        TestServices.topupProcessor(feeFixtures)
                                .process(
                                        "demo-alice",
                                        text("Nạp 50k cho 0981234567"),
                                        null,
                                        readyAi()));
        assertThat(withFee.fee()).isEqualTo(1000);
        assertThat(withFee.totalAmount()).isEqualTo(51000);
        TopupDraftState unknownProvider =
                draft(
                        processor.process(
                                "demo-alice",
                                text("Nạp 50k cho 0551234567"),
                                null,
                                ai(
                                        Map.of(
                                                "phone_number",
                                                List.of(candidate("0551234567", "0551234567")),
                                                "amount",
                                                List.of(candidate(50000, "50k"))))));
        assertThat(unknownProvider.phoneNumber()).isEqualTo("0551234567");
        assertThat(unknownProvider.providerCode()).isNull();
        assertThat(unknownProvider.progress().missingFields()).containsExactly("provider_code");
        assertThat(unknownProvider.status()).isEqualTo("PENDING_INPUT");
    }

    @Test
    void defaultAmountIsOnlyAHintAndNeverFillsAMissingAmount() throws Exception {
        ProcessedTurn result =
                processor.process(
                        "demo-alice",
                        text("Nap cho 0981234567"),
                        null,
                        ai(Map.of("phone_number", List.of(candidate("0981234567", "0981234567")))));
        JsonNode wire = json.valueToTree(ChatMapper.draft(result.draft()));
        assertThat(wire.path("amount").isNull()).isTrue();
        assertThat(wire.path("amountOptions").size()).isEqualTo(8);
        assertThat(wire.path("defaultAmount").asLong()).isEqualTo(100000);
        assertThat(wire.path("status").asString()).isEqualTo("PENDING_INPUT");
    }

    @Test
    void invalidConfiguredDefaultIsNotShownAndChoiceIsStillValidatedAgainstTheCatalog()
            throws Exception {
        Fixtures data =
                new Fixtures("sacompay") {
                    @Override
                    public TopupCatalog topupCatalog() {
                        return new TopupCatalog(List.of(50000L), 100000L, 1000);
                    }
                };
        TopupProcessor p = TestServices.topupProcessor(data);
        TopupDraftState pending =
                draft(
                        p.process(
                                "demo-alice",
                                text("Nap cho 0981234567"),
                                null,
                                ai(
                                        Map.of(
                                                "phone_number",
                                                List.of(candidate("0981234567", "0981234567"))))));
        assertThat(pending.defaultAmount()).isNull();
        assertThat(pending.amount()).isNull();
        TopupDraftState ready =
                draft(
                        p.edit(
                                "demo-alice",
                                pending,
                                new DraftChanges()
                                        .bankCode(null)
                                        .accountNo(null)
                                        .amount(50000L)
                                        .reference(null)
                                        .sourceAccountRef(null)
                                        .phoneNumber(null)));
        assertThat(ready.status()).isEqualTo("PENDING_CONFIRM");
        assertThat(ready.totalAmount()).isEqualTo(51000);
        TopupDraftState invalid =
                draft(
                        p.edit(
                                "demo-alice",
                                pending,
                                new DraftChanges()
                                        .bankCode(null)
                                        .accountNo(null)
                                        .amount(100000L)
                                        .reference(null)
                                        .sourceAccountRef(null)
                                        .phoneNumber(null)));
        assertThat(invalid.amount()).isNull();
        assertThat(invalid.progress().missingFields()).contains("amount");
    }

    @Test
    void selectsDenominationsFromTheDetectedNetwork() throws Exception {
        Fixtures networkCatalog =
                new Fixtures("sacompay") {
                    @Override
                    public TopupCatalog topupCatalog(String providerCode) {
                        assertThat(providerCode).isEqualTo("VIETTEL");
                        return new TopupCatalog(List.of(100000L), 100000L, 0);
                    }
                };
        TopupDraftState pending =
                draft(
                        TestServices.topupProcessor(networkCatalog)
                                .process(
                                        "demo-alice",
                                        text("Nạp 50k cho 0981234567"),
                                        null,
                                        readyAi()));
        assertThat(pending.amount()).isNull();
        assertThat(pending.amountOptions()).containsExactly(100000L);
        assertThat(pending.defaultAmount()).isEqualTo(100000L);
    }
}
