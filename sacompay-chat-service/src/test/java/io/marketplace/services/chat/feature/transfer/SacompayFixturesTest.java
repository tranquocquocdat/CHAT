package io.marketplace.services.chat.feature.transfer;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.TestServices;
import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.client.banking.mock.Fixtures;
import io.marketplace.services.chat.feature.shared.ProcessedTurn;
import io.marketplace.services.chat.model.api.DemoBank;
import io.marketplace.services.chat.model.api.DraftChanges;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.utils.Json;

import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.ObjectMapper;

import java.util.*;
import java.util.List;
import java.util.Map;

class SacompayFixturesTest {
    final Fixtures fixtures = new Fixtures();
    final Json json = new Json(new ObjectMapper());

    ProcessedTurn text(String owner, String message, Map<String, Object> fields) {
        try {
            UnderstandResponse ai =
                    json.mapper.readValue(
                            json.write(
                                    Map.of(
                                            "schema_version",
                                            1,
                                            "request_id",
                                            "request",
                                            "intent",
                                            "transfer.domestic",
                                            "relation",
                                            "new",
                                            "change_type",
                                            "fill",
                                            "language",
                                            "vi",
                                            "fields",
                                            fields,
                                            "bank_resolutions",
                                            resolutions(fields))),
                            UnderstandResponse.class);
            return TestServices.transferProcessor(fixtures)
                    .process(
                            owner,
                            new MessageRequest("client", MessageRequest.TypeEnum.TEXT)
                                    .text(message)
                                    .language("vi")
                                    .image(null),
                            null,
                            ai);
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }

    Map<String, Object> candidate(Object value, String evidence) {
        return Map.of("value", value, "evidence", evidence, "from", "text");
    }

    private List<Map<String, Object>> resolutions(Map<String, Object> fields) {
        List<Map<String, Object>> banks = (List<Map<String, Object>>) fields.get("bank");
        List<Map<String, Object>> accounts = (List<Map<String, Object>>) fields.get("account_no");
        if (banks == null || accounts == null) {
            return List.of();
        }
        String code = fixtures.bankCode((String) banks.getFirst().get("value"));
        return code == null
                ? List.of()
                : List.of(
                        Map.of(
                                "bankCode",
                                code,
                                "status",
                                "resolved",
                                "account_no",
                                accounts.getFirst().get("value")));
    }

    @Test
    void motherUsesSavedBankButOfficialNameFromInquiry() {
        ProcessedTurn result = text("demo-alice", "Chuyển mẹ tiền chợ", Map.of());
        TransferDraftState draft = (TransferDraftState) result.draft();
        assertThat(draft.bankCode()).isEqualTo("970415");
        assertThat(draft.account()).isEqualTo("107870001234");
        assertThat(draft.beneficiaryName()).isEqualTo("NGUYEN THI MAI");
        assertThat(draft.progress().missingFields()).containsExactly("amount");
        assertThat(draft.status()).isEqualTo("PENDING_INPUT");
    }

    @Test
    void bankCatalogMapsProviderAliasesToNapasAndExcludesUnsupportedWallet() {
        assertThat(fixtures.bankCode("TCB")).isEqualTo("970407");
        assertThat(fixtures.bankCode("MBB")).isEqualTo("970422");
        assertThat(fixtures.bankCode("Ngân hàng VietinBank")).isEqualTo("970415");
        assertThat(fixtures.bankCode("546034")).isEqualTo("546034");
        assertThat(
                        fixtures.demoCatalog("demo-alice").getBanks().stream()
                                .filter(DemoBank::getSupported))
                .hasSize(22);
        assertThat(fixtures.bankCode("EWDEMO")).isNull();
        assertThat(fixtures.verifiedUnsupportedBank("EWDEMO", "Ví điện tử Demo")).isTrue();
        assertThat(fixtures.verifiedUnsupportedBank("EWDEMO", "500k")).isFalse();
        assertThat(fixtures.verifiedUnsupportedBank("TCB", "Techcombank")).isFalse();
    }

    @Test
    void everySupportedBankCodeCopiedFromTheDirectoryResolvesToItsBin() {
        for (String dataset : List.of("legacy", "sacompay")) {
            Fixtures selected = new Fixtures(dataset);
            for (DemoBank bank : selected.demoCatalog("demo-alice").getBanks()) {
                if (bank.getSupported()) {
                    assertThat(selected.bankCode(bank.getProviderCode()))
                            .as(dataset + " / " + bank.getProviderCode())
                            .isEqualTo(bank.getCode());
                }
            }
        }
    }

    @Test
    void officialLookupUsesBothBankAndExactAccountIncludingLeadingZero() {
        assertThat(fixtures.lookup("970436", "0123456789").name()).isEqualTo("NGUYEN VAN CUONG");
        assertThat(fixtures.lookup("970422", "0123456789").name()).isEqualTo("TRAN MINH TUAN");
        assertThat(fixtures.lookup("970416", "0123456789").name()).isEqualTo("LE THI BICH");
        assertThat(fixtures.lookup("970436", "123456789")).isNull();
        assertThat(fixtures.lookup("970436", "unknown")).isNull();
        assertThat(fixtures.risky("970436", "0999000002")).isTrue();
        assertThat(fixtures.risky("970436", "0999000003")).isTrue();
        assertThat(fixtures.risky("970436", "0999000004")).isFalse();
    }

    @Test
    void savedNicknamesResolveLocallyAndDuplicateNamesRequireExplicitDestination() {
        for (String message : List.of("Chuyển anh Cường 500k", "chuyen cuong 500k")) {
            ProcessedTurn result =
                    text(
                            "demo-alice",
                            message,
                            Map.of("amount", List.of(candidate(500000, "500k"))));
            assertThat(result.draft().status()).isEqualTo("PENDING_INPUT");
            TransferDraftState draft = (TransferDraftState) result.draft();
            assertThat(draft.beneficiaryName()).isNull();
            assertThat(draft.beneficiaryOptions()).hasSize(2);
            assertThat(draft.beneficiaryOptions())
                    .extracting(option -> option.getAccountNo())
                    .containsExactlyInAnyOrder("0123456789", "19030000998866");
        }
        ProcessedTurn duplicate =
                text(
                        "demo-alice",
                        "Chuyển Anh Nam 500k",
                        Map.of("amount", List.of(candidate(500000, "500k"))));
        assertThat(duplicate.draft().status()).isEqualTo("PENDING_INPUT");
        assertThat(duplicate.draft().progress().missingFields())
                .containsExactly("bank", "account_no");
        assertThat(((TransferDraftState) duplicate.draft()).account()).isNull();
    }

    @Test
    void fullOfficialNameWithVietnameseAccentsResolvesSavedRecipient() {
        ProcessedTurn result =
                text(
                        "demo-alice",
                        "Chuyển cho Phạm Văn Tú 500k",
                        Map.of("amount", List.of(candidate(500000, "500k"))));
        TransferDraftState draft = (TransferDraftState) result.draft();
        assertThat(draft.status()).isEqualTo("PENDING_CONFIRM");
        assertThat(draft.bankCode()).isEqualTo("970422");
        assertThat(draft.account()).isEqualTo("0911223344");
        assertThat(draft.beneficiaryName()).isEqualTo("PHAM VAN TU");
    }

    @Test
    void unknownEmptyAndSubstringAliasesNeverInventRecipient() {
        for (List<String> input :
                List.of(
                        List.of("demo-empty", "Chuyển Cường 500k"),
                        List.of("demo-alice", "Chuyển lần này 500k"),
                        List.of("demo-alice", "Chuyển Lananh 500k"),
                        List.of("demo-alice", "Chuyển Huy 500k"))) {
            ProcessedTurn result =
                    text(
                            input.get(0),
                            input.get(1),
                            Map.of("amount", List.of(candidate(500000, "500k"))));
            assertThat(((TransferDraftState) result.draft()).account())
                    .as(input.toString())
                    .isNull();
            assertThat(result.draft().status()).isEqualTo("PENDING_INPUT");
        }
    }

    @Test
    void virtualAccountTextAndEditPreserveIdentifierWithoutTreatingItAsAmount() {
        ProcessedTurn result =
                text(
                        "demo-alice",
                        "Chuyển CAKE STK V0888309634187 500k",
                        Map.of(
                                "bank",
                                List.of(candidate("CAKE", "CAKE")),
                                "account_no",
                                List.of(candidate("V0888309634187", "V0888309634187")),
                                "amount",
                                List.of(candidate(500000, "500k"))));
        assertThat(result.draft().status()).isEqualTo("PENDING_CONFIRM");
        assertThat(((TransferDraftState) result.draft()).account()).isEqualTo("V0888309634187");
        assertThat(((TransferDraftState) result.draft()).beneficiaryName())
                .isEqualTo("CHO TOT - 3096341");
        assertThatCode(
                        () ->
                                TestServices.draftActions()
                                        .validateChanges(
                                                new DraftChanges()
                                                        .bankCode(null)
                                                        .accountNo("BDSVNA00542071")
                                                        .amount(null)
                                                        .reference(null)
                                                        .sourceAccountRef(null)
                                                        .phoneNumber(null)))
                .doesNotThrowAnyException();
        // Account format is enforced by the generated OpenAPI model at the HTTP boundary.
        try (ValidatorFactory factory =
                jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            assertThat(factory.getValidator().validate(new DraftChanges().accountNo("INVALID!")))
                    .anyMatch(
                            violation ->
                                    violation.getPropertyPath().toString().equals("accountNo"));
        }
    }

    @Test
    void usesTheAiExtractedAmountWithoutParsingSentenceEvidence() {
        ProcessedTurn result =
                text(
                        "demo-alice",
                        "Chuyển Anh Nam 500k",
                        Map.of("amount", List.of(candidate(500000, "Chuyển Anh Nam 500k"))));
        assertThat(result.draft().amount()).isEqualTo(500000L);
        for (String evidence :
                List.of(
                        "Chuyển mẹ 500k hoặc 600k",
                        "Chuyển mẹ 500k hoặc 600000",
                        "Không chuyển 500k, chuyển 600000",
                        "Chuyển mẹ -500k",
                        "Chuyển mẹ - 500k",
                        "Chuyển mẹ 500kabc",
                        "Chuyển mẹ 500k.5",
                        "Chuyển STK 500000k",
                        "Chuyển STK 500k000",
                        "Chuyển STK 500000")) {
            ProcessedTurn rejected =
                    text(
                            "demo-alice",
                            evidence,
                            Map.of("amount", List.of(candidate(500000, evidence))));
            assertThat(rejected.draft().amount()).as(evidence).isEqualTo(500000L);
        }
        String withAccount = "Chuyển Cường 500k tới VCB STK 0123456789";
        assertThat(
                        text(
                                        "demo-alice",
                                        withAccount,
                                        Map.of("amount", List.of(candidate(500000, withAccount))))
                                .draft()
                                .amount())
                .isEqualTo(500000L);
    }
}
