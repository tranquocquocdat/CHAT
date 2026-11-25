package vn.sacompay.chat.transfer;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

import vn.sacompay.chat.ai.AiClient;
import vn.sacompay.chat.api.dto.DraftChanges;
import vn.sacompay.chat.api.dto.MessageRequest;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.media.VietQrDecoder;
import vn.sacompay.chat.model.TaskDraft;
import vn.sacompay.chat.support.ApiException;
import vn.sacompay.chat.support.Json;

import java.util.*;

class SacompayFixturesTest {
    final Fixtures fixtures = new Fixtures();
    final Json json = new Json(new ObjectMapper());

    TestTransferProcessor processor(Map<String, Object> fields) {
        var ai =
                new AiClient(json, fixtures, "http://127.0.0.1:1", "unused", 50) {
                    @Override
                    public Answer understand(
                            String turn,
                            MessageRequest input,
                            TaskDraft draft,
                            VietQrDecoder.Decoded qr) {
                        return new Answer(
                                json.mapper.convertValue(
                                        json.node(
                                                json.write(
                                                        Map.of(
                                                                "intent",
                                                                "transfer.domestic",
                                                                "relation",
                                                                draft == null ? "new" : "continue",
                                                                "change_type",
                                                                "fill",
                                                                "fields",
                                                                fields))),
                                        vn.sacompay.chat.ai.dto.UnderstandResponse.class),
                                null);
                    }
                };
        return new TestTransferProcessor(fixtures, ai);
    }

    TestTransferProcessor.Result text(String owner, String message, Map<String, Object> fields) {
        return processor(fields)
                .process(owner, "turn", Map.of("type", "TEXT", "text", message), null, null);
    }

    Map<String, Object> candidate(Object value, String evidence) {
        return Map.of("value", value, "evidence", evidence, "from", "text");
    }

    @Test
    void motherUsesSavedBankButOfficialNameFromInquiry() {
        var result = text("demo-alice", "Chuyển mẹ tiền chợ", Map.of());
        var draft = (TransferDraft) result.draft();
        assertThat(draft.bankCode()).isEqualTo("970415");
        assertThat(draft.account()).isEqualTo("107870001234");
        assertThat(draft.beneficiaryName()).isEqualTo("NGUYEN THI MAI");
        assertThat(result.phase().name()).isEqualTo("NEED_INFO");
    }

    @Test
    void bankCatalogMapsProviderAliasesToNapasAndExcludesUnsupportedWallet() {
        assertThat(fixtures.bankCode("TCB")).isEqualTo("970407");
        assertThat(fixtures.bankCode("MBB")).isEqualTo("970422");
        assertThat(fixtures.bankCode("Ngân hàng VietinBank")).isEqualTo("970415");
        assertThat(fixtures.bankCode("546034")).isEqualTo("546034");
        assertThat(
                        fixtures.demoCatalog("demo-alice").banks().stream()
                                .filter(vn.sacompay.chat.demo.DemoCatalog.Bank::supported))
                .hasSize(22);
        assertThat(fixtures.bankCode("EWDEMO")).isNull();
        assertThat(fixtures.verifiedUnsupportedBank("EWDEMO", "Ví điện tử Demo")).isTrue();
        assertThat(fixtures.verifiedUnsupportedBank("EWDEMO", "500k")).isFalse();
        assertThat(fixtures.verifiedUnsupportedBank("TCB", "Techcombank")).isFalse();
    }

    @Test
    void everySupportedBankCodeCopiedFromTheDirectoryResolvesToItsBin() {
        for (String dataset : List.of("legacy", "sacompay")) {
            var selected = new Fixtures(dataset);
            for (var bank : selected.demoCatalog("demo-alice").banks())
                if (bank.supported())
                    assertThat(selected.bankCode(bank.provider_code()))
                            .as(dataset + " / " + bank.provider_code())
                            .isEqualTo(bank.code());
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
    void savedNicknamesResolveLocallyAndDuplicateNamesRequireSelection() {
        for (String message : List.of("Chuyển Cường 500k", "chuyen cuong 500k")) {
            var result =
                    text(
                            "demo-alice",
                            message,
                            Map.of("amount", List.of(candidate(500000, "500k"))));
            assertThat(result.phase().name()).isEqualTo("ENOUGH_INFO");
            assertThat(((TransferDraft) result.draft()).beneficiaryName())
                    .isEqualTo("NGUYEN VAN CUONG");
            assertThat(((TransferDraft) result.draft()).recipientInContacts()).isTrue();
        }
        var duplicate =
                text(
                        "demo-alice",
                        "Chuyển Anh Nam 500k",
                        Map.of("amount", List.of(candidate(500000, "500k"))));
        assertThat(duplicate.phase().name()).isEqualTo("NEED_SELECTION");
        assertThat(((TransferDraft) duplicate.draft()).options()).hasSize(2);
        assertThat(((TransferDraft) duplicate.draft()).account()).isNull();
    }

    @Test
    void unknownEmptyAndSubstringAliasesNeverInventRecipient() {
        for (var input :
                List.of(
                        List.of("demo-empty", "Chuyển Cường 500k"),
                        List.of("demo-alice", "Chuyển lần này 500k"),
                        List.of("demo-alice", "Chuyển Lananh 500k"),
                        List.of("demo-alice", "Chuyển Huy 500k"))) {
            var result =
                    text(
                            input.get(0),
                            input.get(1),
                            Map.of("amount", List.of(candidate(500000, "500k"))));
            assertThat(((TransferDraft) result.draft()).account()).as(input.toString()).isNull();
            assertThat(result.phase().name()).isEqualTo("NEED_INFO");
        }
    }

    @Test
    void virtualAccountTextAndEditPreserveIdentifierWithoutTreatingItAsAmount() {
        var result =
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
        assertThat(result.phase().name()).isEqualTo("ENOUGH_INFO");
        assertThat(((TransferDraft) result.draft()).account()).isEqualTo("V0888309634187");
        assertThat(((TransferDraft) result.draft()).beneficiaryName())
                .isEqualTo("CHO TOT - 3096341");
        assertThatCode(
                        () ->
                                DraftActions.validateChanges(
                                        new DraftChanges(
                                                null, "BDSVNA00542071", null, null, null, null)))
                .doesNotThrowAnyException();
        assertThatThrownBy(
                        () ->
                                DraftActions.validateChanges(
                                        new DraftChanges(null, "INVALID!", null, null, null, null)))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void remoteSentenceEvidenceAcceptsOnlyOneUnambiguousVerifiedAmount() {
        var result =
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
            var rejected =
                    text(
                            "demo-alice",
                            evidence,
                            Map.of("amount", List.of(candidate(500000, evidence))));
            assertThat(rejected.draft().amount()).as(evidence).isNull();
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
