package vn.sacompay.chat.transfer;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

import vn.sacompay.chat.ai.AiClient;
import vn.sacompay.chat.application.ProcessedTurn;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.media.VietQrDecoder;
import vn.sacompay.chat.support.Json;

import java.util.*;

class ResponseMappingTest {
    final Json json = new Json(new ObjectMapper());
    final Fixtures fixtures = new Fixtures("legacy");
    final TransferProcessor processor = new TransferProcessor(fixtures, null);

    Map<String, Object> draft() {
        return processor.newDraft();
    }

    Map<String, Object> text(ProcessedTurn result) {
        return result.blocks().stream()
                .filter(b -> "text".equals(b.get("type")))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void draftDoesNotEmbedBankCatalogEvenWhenResumingLegacyState() {
        var d = draft();
        d.put("bank_options", List.of(Map.of("code", "970436", "name", "Vietcombank")));
        var result = processor.render(d, new ArrayList<>());
        assertThat(result.draft()).doesNotContainKey("bank_options");
        var block =
                result.blocks().stream()
                        .filter(b -> "transfer_draft".equals(b.get("type")))
                        .findFirst()
                        .orElseThrow();
        assertThat(Json.map(block.get("draft"))).doesNotContainKey("bank_options");
    }

    @Test
    void asksBankThenAccountThenAmountWithStableCopyCodesAndDefaultContent() {
        var d = draft();
        assertThat(text(processor.render(d, new ArrayList<>())).get("tb_code")).isEqualTo("TB-08");
        d.put("target_bank", processor.bank("970436"));
        assertThat(text(processor.render(d, new ArrayList<>())).get("tb_code"))
                .isEqualTo("DEMO-ASK-ACCOUNT");
        d.put("target_account", "0123456789");
        d.put("beneficiary_name", "NGUYEN THI LAN");
        var result = processor.render(d, new ArrayList<>());
        assertThat(text(result).get("tb_code")).isEqualTo("DEMO-ASK-AMOUNT");
        assertThat(d.get("transfer_content")).isEqualTo("Chuyen tien Sami");
        assertThat(Json.map(d.get("field_states")).get("amount")).isEqualTo("missing");
        assertThat(result.blocks()).anyMatch(b -> "amount_suggestions".equals(b.get("type")));
    }

    @Test
    void neverMarksReadyWithoutOfficialNameOrSourceAndUsesLookupRecoveryCopy() {
        var d = draft();
        d.put("target_bank", processor.bank("970436"));
        d.put("target_account", "0999999999");
        d.put("amount", 500000);
        var result = processor.render(d, new ArrayList<>());
        assertThat(result.phase()).isEqualTo("NEED_INFO");
        assertThat(text(result).get("tb_code")).isEqualTo("DEMO-LOOKUP-NOT-FOUND");
        assertThat(Json.map(d.get("field_states")).get("account_no")).isEqualTo("error");
        processor.setRecipient(d, fixtures.lookup("970436", "0123456789"));
        d.put("source_account", null);
        assertThat(processor.render(d, new ArrayList<>()).phase()).isEqualTo("NEED_INFO");
    }

    @Test
    void readyIncludesReviewGateAndNewRecipientWarningWithoutRetiredNotice() {
        var d = draft();
        processor.setRecipient(d, fixtures.lookup("970436", "0123456789"));
        d.put("amount", 500000);
        d.put("_recipient_in_contacts", false);
        var result = processor.render(d, new ArrayList<>());
        assertThat(result.phase()).isEqualTo("ENOUGH_INFO");
        assertThat(d.get("review_ready")).isEqualTo(true);
        assertThat(text(result).get("tb_code")).isEqualTo("TB-36");
        assertThat(result.blocks()).noneMatch(b -> "TB-30".equals(b.get("tb_code")));
        assertThat(result.blocks())
                .anyMatch(
                        b ->
                                "TB-NEW-ACC-1".equals(b.get("tb_code"))
                                        && "warning".equals(b.get("level")));
        assertThat(Json.map(d.get("action_button")).get("enabled")).isEqualTo(false);
    }

    @Test
    void allSevenMissingCombinationsAskOnlyTheFirstMissingField() {
        for (int mask = 0; mask < 7; mask++) {
            var d = draft();
            if ((mask & 1) != 0) d.put("target_bank", processor.bank("970436"));
            if ((mask & 2) != 0) {
                d.put("target_account", "0123456789");
                if ((mask & 1) != 0) d.put("beneficiary_name", "NGUYEN THI LAN");
            }
            if ((mask & 4) != 0) d.put("amount", 500000);
            String expected =
                    (mask & 1) == 0
                            ? "TB-08"
                            : (mask & 2) == 0 ? "DEMO-ASK-ACCOUNT" : "DEMO-ASK-AMOUNT";
            var result = processor.render(d, new ArrayList<>());
            assertThat(text(result).get("tb_code")).as("mask %s", mask).isEqualTo(expected);
            assertThat(result.phase()).isEqualTo("NEED_INFO");
            assertThat(result.blocks()).anyMatch(b -> "transfer_draft".equals(b.get("type")));
        }
    }

    TestTransferProcessor stub(Map<String, Object> fields) {
        AiClient ai =
                new AiClient(json, fixtures, "http://127.0.0.1:1", "demo", 100) {
                    @Override
                    public Answer understand(
                            String turn,
                            Map<String, Object> input,
                            Map<String, Object> previous,
                            VietQrDecoder.Decoded qr) {
                        return new Answer(
                                json.mapper.convertValue(
                                        json.node(
                                                json.write(
                                                        Map.of(
                                                                "intent",
                                                                "transfer.domestic",
                                                                "relation",
                                                                previous == null
                                                                        ? "new"
                                                                        : "continue",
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

    Map<String, Object> candidate(Object value, String evidence) {
        return Map.of("value", value, "evidence", evidence, "from", "text");
    }

    @Test
    void noContactMatchKeepsMoneyAndExplainsHowToEnterNewRecipient() {
        var p = stub(Map.of("amount", List.of(candidate(500000, "500k"))));
        var result =
                p.process(
                        "demo-empty",
                        "turn",
                        Map.of("type", "TEXT", "text", "Chuyển mẹ 500k"),
                        null,
                        null);
        assertThat(result.draft().get("amount")).isEqualTo(500000L);
        assertThat(text(result).get("tb_code")).isEqualTo("TB-08");
        assertThat(result.blocks())
                .anyMatch(b -> "DEMO-CONTACT-NOT-FOUND".equals(b.get("tb_code")));
    }

    @Test
    void amountAmbiguityUsesScopedSelectionAndAcceptsOnlyChosenVerifiedValue() {
        var d = draft();
        processor.setRecipient(d, fixtures.lookup("970436", "0123456789"));
        d.put("amount", 100000);
        var p =
                stub(
                        Map.of(
                                "amount",
                                List.of(candidate(500000, "500k"), candidate(600000, "600k"))));
        var ambiguous =
                p.process(
                        "demo-alice",
                        "turn",
                        Map.of("type", "TEXT", "text", "500k hoặc 600k"),
                        d,
                        null);
        assertThat(ambiguous.phase()).isEqualTo("NEED_SELECTION");
        assertThat(ambiguous.draft().get("amount")).isNull();
        var block =
                ambiguous.blocks().stream()
                        .filter(b -> "option_list".equals(b.get("type")))
                        .findFirst()
                        .orElseThrow();
        var chosen = Json.map(((List<?>) block.get("options")).get(1));
        var action =
                Map.of(
                        "draft_id",
                        d.get("draft_id"),
                        "version",
                        1,
                        "option_ref",
                        chosen.get("ref"));
        var result =
                p.process(
                        "demo-alice",
                        "turn2",
                        Map.of("type", "ACTION", "action", action),
                        ambiguous.draft(),
                        null);
        assertThat(result.phase()).isEqualTo("ENOUGH_INFO");
        assertThat(result.draft().get("amount")).isEqualTo(600000L);
        assertThat(result.blocks()).noneMatch(b -> "option_list".equals(b.get("type")));
    }

    @Test
    void qrAndContactReadyDraftsUseDocumentedOriginMessages() {
        var p = stub(Map.of("amount", List.of(candidate(500000, "500k"))));
        var fromContact =
                p.process(
                        "demo-alice",
                        "turn",
                        Map.of("type", "TEXT", "text", "Chuyển mẹ 500k"),
                        null,
                        null);
        assertThat(text(fromContact).get("tb_code")).isEqualTo("TB-03");
        var fromQr =
                p.process(
                        "demo-empty",
                        "qr",
                        Map.of("type", "IMAGE"),
                        null,
                        new VietQrDecoder.Decoded(
                                "970436", "0123456789", 500000L, "TIEN CHO", true));
        assertThat(text(fromQr).get("tb_code")).isEqualTo("TB-02");
        assertThat(fromQr.blocks()).anyMatch(b -> "TB-NEW-ACC-1".equals(b.get("tb_code")));
        assertThat(Json.map(fromQr.draft().get("sources")).get("bank")).isEqualTo("qr");
    }

    @Test
    void beneficiarySelectionCanInterruptAmountSelectionAndResumeItAfterward() {
        var amounts =
                stub(
                        Map.of(
                                "amount",
                                List.of(candidate(500000, "500k"), candidate(600000, "600k"))));
        var first =
                amounts.process(
                        "demo-duplicate",
                        "a",
                        Map.of("type", "TEXT", "text", "Chuyển 500k hoặc 600k"),
                        null,
                        null);
        var contacts = stub(Map.of());
        var second =
                contacts.process(
                        "demo-duplicate",
                        "b",
                        Map.of("type", "TEXT", "text", "mẹ"),
                        first.draft(),
                        null);
        assertThat(second.draft().get("_option_field")).isNull();
        var options =
                second.blocks().stream()
                        .filter(b -> "option_list".equals(b.get("type")))
                        .findFirst()
                        .orElseThrow();
        var option = Json.map(((List<?>) options.get("options")).getFirst());
        var action =
                Map.of(
                        "draft_id",
                        second.draft().get("draft_id"),
                        "version",
                        1,
                        "option_ref",
                        option.get("ref"));
        var selected =
                contacts.process(
                        "demo-duplicate",
                        "c",
                        Map.of("type", "ACTION", "action", action),
                        second.draft(),
                        null);
        assertThat(selected.draft().get("beneficiary_name")).isEqualTo("NGUYEN THI LAN");
        assertThat(selected.draft().get("_option_field")).isEqualTo("amount");
        assertThat(selected.phase()).isEqualTo("NEED_SELECTION");
    }

    @Test
    void explicitDestinationCorrectionDoesNotClaimItCameFromContacts() {
        var previous = draft();
        processor.setRecipient(previous, fixtures.lookup("970436", "0123456789"));
        previous.put("_origin", "beneficiary");
        var p =
                stub(
                        Map.of(
                                "bank",
                                List.of(candidate("MB", "MB")),
                                "account_no",
                                List.of(candidate("0000123456", "0000123456")),
                                "amount",
                                List.of(candidate(500000, "500k"))));
        var result =
                p.process(
                        "demo-alice",
                        "c",
                        Map.of("type", "TEXT", "text", "đổi mẹ sang MB STK 0000123456 500k"),
                        previous,
                        null);
        assertThat(text(result).get("tb_code")).isEqualTo("TB-36");
        assertThat(result.blocks()).anyMatch(b -> "TB-NEW-ACC-1".equals(b.get("tb_code")));
    }
}
