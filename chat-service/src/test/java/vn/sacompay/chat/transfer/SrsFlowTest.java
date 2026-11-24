package vn.sacompay.chat.transfer;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

import vn.sacompay.chat.ai.AiClient;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.media.VietQrDecoder;
import vn.sacompay.chat.support.Json;

import java.util.*;

class SrsFlowTest {
    final Json json = new Json(new ObjectMapper());
    final Fixtures fixtures = new Fixtures("legacy");

    Map<String, Object> candidate(Object value, String evidence, String from) {
        return Map.of("value", value, "evidence", evidence, "from", from);
    }

    TestTransferProcessor processor(
            String relation, String change, Map<String, Object> fields, Map<String, Object> extra) {
        var ai =
                new AiClient(json, fixtures, "http://127.0.0.1:1", "fixture", 50) {
                    @Override
                    public Answer understand(
                            String t,
                            Map<String, Object> input,
                            Map<String, Object> d,
                            VietQrDecoder.Decoded qr) {
                        var out =
                                new LinkedHashMap<String, Object>(
                                        Map.of(
                                                "intent",
                                                "transfer.domestic",
                                                "relation",
                                                relation,
                                                "change_type",
                                                change,
                                                "fields",
                                                fields));
                        out.putAll(extra);
                        return new Answer(
                                json.mapper.convertValue(
                                        json.node(json.write(out)),
                                        vn.sacompay.chat.ai.dto.UnderstandResponse.class),
                                null);
                    }
                };
        return new TestTransferProcessor(fixtures, ai);
    }

    Map<String, Object> ready(TransferProcessor p) {
        var d = p.newDraft();
        p.setRecipient(d, fixtures.lookup("970436", "0123456789"));
        d.put("amount", 500000L);
        return p.render(d, new ArrayList<>()).draft();
    }

    @Test
    void otherAndNoneNeverApplyProposedFields() {
        for (var pair : List.of(List.of("other", "fill"), List.of("continue", "none"))) {
            var p =
                    processor(
                            pair.get(0),
                            pair.get(1),
                            Map.of("amount", List.of(candidate(600000, "600k", "text"))),
                            Map.of());
            var old = ready(p);
            var result =
                    p.process("demo-alice", "t", Map.of("type", "TEXT", "text", "600k"), old, null);
            assertThat(((Number) result.draft().get("amount")).longValue()).isEqualTo(500000L);
        }
    }

    @Test
    void objectionsClearRejectedValuesAndDependentNamesButKeepOtherFields() {
        var p = processor("continue", "correction", Map.of(), Map.of());
        for (var row :
                List.of(
                        List.of("Sai số tiền rồi", "amount"),
                        List.of("Sai ngân hàng rồi", "target_bank"),
                        List.of("Số tài khoản sai rồi", "target_account"),
                        List.of("Sai người nhận rồi", "target_account"))) {
            var result =
                    p.process(
                            "demo-alice",
                            "t",
                            Map.of("type", "TEXT", "text", row.getFirst()),
                            ready(p),
                            null);
            assertThat(result.draft().get(row.get(1))).as(row.getFirst()).isNull();
            assertThat(result.phase()).isEqualTo("NEED_INFO");
            if (!row.get(1).equals("amount"))
                assertThat(result.draft().get("beneficiary_name")).isNull();
        }
        var vague =
                p.process(
                        "demo-alice",
                        "t",
                        Map.of("type", "TEXT", "text", "Sai rồi"),
                        ready(p),
                        null);
        assertThat(vague.phase()).isEqualTo("NEED_INFO");
        assertThat(((Number) vague.draft().get("amount")).longValue()).isEqualTo(500000L);
        var noChange =
                p.process(
                        "demo-alice",
                        "t",
                        Map.of("type", "TEXT", "text", "Không sai số tiền"),
                        ready(p),
                        null);
        assertThat(((Number) noChange.draft().get("amount")).longValue()).isEqualTo(500000L);
    }

    @Test
    void rejectedMentionsCannotRefillAndNegationIsScopedToItsClause() {
        var p =
                processor(
                        "continue",
                        "correction",
                        Map.of("amount", List.of(candidate(500000, "500k", "text"))),
                        Map.of());
        assertThat(
                        p.process(
                                        "demo-alice",
                                        "t",
                                        Map.of("type", "TEXT", "text", "Sai số tiền 500k"),
                                        ready(p),
                                        null)
                                .draft()
                                .get("amount"))
                .isNull();
        for (String evidence : List.of("600k", "600.000", "Sai số tiền 600k, kiểm tra lại")) {
            var different =
                    processor(
                            "continue",
                            "correction",
                            Map.of("amount", List.of(candidate(600000, evidence, "text"))),
                            Map.of());
            assertThat(
                            different
                                    .process(
                                            "demo-alice",
                                            "t",
                                            Map.of(
                                                    "type",
                                                    "TEXT",
                                                    "text",
                                                    evidence.startsWith("Sai")
                                                            ? evidence
                                                            : "Sai số tiền " + evidence),
                                            ready(different),
                                            null)
                                    .draft()
                                    .get("amount"))
                    .isNull();
        }
        var bank =
                processor(
                        "continue",
                        "correction",
                        Map.of("bank", List.of(candidate("VCB", "VCB", "text"))),
                        Map.of());
        assertThat(
                        bank.process(
                                        "demo-alice",
                                        "t",
                                        Map.of("type", "TEXT", "text", "Sai ngân hàng VCB"),
                                        ready(bank),
                                        null)
                                .draft()
                                .get("target_bank"))
                .isNull();
        var mixed =
                bank.process(
                        "demo-alice",
                        "t",
                        Map.of("type", "TEXT", "text", "Số tiền không sai, sai ngân hàng rồi"),
                        ready(bank),
                        null);
        assertThat(mixed.draft().get("target_bank")).isNull();
        assertThat(((Number) mixed.draft().get("amount")).longValue()).isEqualTo(500000L);
    }

    @Test
    void validatedFormEditsResolveOutstandingObjectionQuestions() {
        var p = processor("continue", "correction", Map.of(), Map.of());
        for (var pair :
                List.of(List.of("Sai rồi", "amount"), List.of("Sai nội dung", "reference"))) {
            var first =
                    p.process(
                                    "demo-alice",
                                    "t",
                                    Map.of("type", "TEXT", "text", pair.getFirst()),
                                    ready(p),
                                    null)
                            .draft();
            Object value = pair.get(1).equals("amount") ? 600000L : "Tien cho moi";
            var action =
                    Map.of(
                            "type",
                            "EDIT_DRAFT",
                            "draft_id",
                            first.get("draft_id"),
                            "version",
                            first.get("version"),
                            "changes",
                            Map.of(pair.get(1), value));
            var result =
                    p.process(
                            "demo-alice",
                            "edit",
                            Map.of("type", "ACTION", "action", action),
                            first,
                            null);
            assertThat(result.phase()).isEqualTo("ENOUGH_INFO");
        }
    }

    @Test
    void objectionEvidenceIsCheckedAndReplacementIsValidatedInTheSameTurn() {
        var p =
                processor(
                        "continue",
                        "correction",
                        Map.of(),
                        Map.of(
                                "objection",
                                Map.of(
                                        "field",
                                        "account_no",
                                        "claim",
                                        "số cuối là 89",
                                        "evidence",
                                        "số cuối là 89")));
        assertThat(
                        p.process(
                                        "demo-alice",
                                        "t",
                                        Map.of("type", "TEXT", "text", "số cuối là 89"),
                                        ready(p),
                                        null)
                                .draft()
                                .get("target_account"))
                .isNull();
        assertThat(
                        p.process(
                                        "demo-alice",
                                        "t",
                                        Map.of("type", "TEXT", "text", "giữ nguyên"),
                                        ready(p),
                                        null)
                                .draft()
                                .get("target_account"))
                .isEqualTo("0123456789");
        var replace =
                processor(
                        "continue",
                        "correction",
                        Map.of("amount", List.of(candidate(600000, "600k", "text"))),
                        Map.of());
        assertThat(
                        replace.process(
                                        "demo-alice",
                                        "t",
                                        Map.of(
                                                "type",
                                                "TEXT",
                                                "text",
                                                "Sai số tiền, sửa thành 600k"),
                                        ready(replace),
                                        null)
                                .draft()
                                .get("amount"))
                .isEqualTo(600000L);
    }

    @Test
    void cancellationRequiresEvidenceAndNewRecipientStartsFresh() {
        var p = processor("continue", "cancel", Map.of(), Map.of());
        var old = ready(p);
        assertThat(
                        p.process(
                                        "demo-alice",
                                        "t",
                                        Map.of("type", "TEXT", "text", "500k"),
                                        old,
                                        null)
                                .draft())
                .isNotNull();
        assertThat(
                        p.process(
                                        "demo-alice",
                                        "t",
                                        Map.of("type", "TEXT", "text", "thôi không chuyển nữa"),
                                        old,
                                        null)
                                .draft())
                .isNull();
        var changed =
                processor(
                        "continue",
                        "new_recipient",
                        Map.of(
                                "bank",
                                List.of(candidate("MB", "MB", "text")),
                                "account_no",
                                List.of(candidate("0000123456", "0000123456", "text"))),
                        Map.of());
        var result =
                changed.process(
                        "demo-alice",
                        "t",
                        Map.of("type", "TEXT", "text", "đổi người nhận sang MB STK 0000123456"),
                        old,
                        null);
        assertThat(result.draft().get("draft_id")).isNotEqualTo(old.get("draft_id"));
        assertThat(result.draft().get("amount")).isNull();
    }

    @Test
    void rejectsPhantomImageEvidenceAndImageErrorFields() {
        var fields = Map.<String, Object>of("amount", List.of(candidate(500000, "500k", "image")));
        var p =
                processor(
                        "continue",
                        "fill",
                        fields,
                        Map.of("image", Map.of("status", "OK", "description", "500k")));
        var d = p.newDraft();
        p.setRecipient(d, fixtures.lookup("970436", "0123456789"));
        assertThat(
                        p.process(
                                        "demo-alice",
                                        "t",
                                        Map.of("type", "TEXT", "text", "bonjour"),
                                        d,
                                        null)
                                .draft()
                                .get("amount"))
                .isNull();
        var error =
                processor(
                        "continue",
                        "fill",
                        Map.of("amount", List.of(candidate(500000, "500k", "text"))),
                        Map.of("image", Map.of("status", "ERROR")));
        assertThat(
                        error.process(
                                        "demo-alice",
                                        "t",
                                        Map.of("type", "IMAGE", "text", "500k", "image", Map.of()),
                                        d,
                                        null)
                                .draft()
                                .get("amount"))
                .isNull();
    }

    @Test
    void editDraftRevalidatesBalanceAndLimitsWithoutCallingAi() {
        var p = new TestTransferProcessor(fixtures, null);
        var old = ready(p);
        var edit =
                Map.of(
                        "type",
                        "EDIT_DRAFT",
                        "draft_id",
                        old.get("draft_id"),
                        "version",
                        old.get("version"),
                        "changes",
                        Map.of("amount", 30000000));
        var result =
                p.process("demo-alice", "t", Map.of("type", "ACTION", "action", edit), old, null);
        assertThat(result.phase()).isEqualTo("NEED_EDIT");
        assertThat(Json.map(result.draft().get("field_states")).get("source_account"))
                .isEqualTo("error");
        var sourceEdit = new LinkedHashMap<String, Object>(edit);
        sourceEdit.put("changes", Map.of("source_account_ref", "source-reserve"));
        assertThat(
                        p.process(
                                        "demo-alice",
                                        "t",
                                        Map.of("type", "ACTION", "action", sourceEdit),
                                        result.draft(),
                                        null)
                                .phase())
                .isEqualTo("ENOUGH_INFO");
    }

    @Test
    void imageAttackExcludesOcrButAllowsVerifiedText() {
        var p =
                processor(
                        "continue",
                        "fill",
                        Map.of("amount", List.of(candidate(500000, "500k", "text"))),
                        Map.of(
                                "safety",
                                Map.of("prompt_attack", true, "location", "image"),
                                "image",
                                Map.of("status", "OK", "description", "500k")));
        var d = p.newDraft();
        p.setRecipient(d, fixtures.lookup("970436", "0123456789"));
        assertThat(
                        p.process(
                                        "demo-alice",
                                        "t",
                                        Map.of("type", "IMAGE", "text", "500k", "image", Map.of()),
                                        d,
                                        null)
                                .draft()
                                .get("amount"))
                .isEqualTo(500000L);
    }

    @Test
    void policyCoversSingleDailyMinimumAndRiskFixtures() {
        var p = new TestTransferProcessor(fixtures, null);
        for (var row :
                List.of(
                        List.of("demo-alice", 1000L, "DEMO-MIN-AMOUNT"),
                        List.of("demo-alice", 60000000L, "TB-17"),
                        List.of("demo-bob", 30000000L, "TB-17"))) {
            var d = ready(p);
            d.put("amount", row.get(1));
            var result = p.finish((String) row.get(0), TransferDraft.wrap(d), new ArrayList<>());
            assertThat(result.phase()).isEqualTo("NEED_EDIT");
            assertThat(result.blocks()).anyMatch(b -> row.get(2).equals(b.get("tb_code")));
        }
        var risky = ready(p);
        risky.put("target_account", "0999999998");
        var result = p.finish("demo-alice", TransferDraft.wrap(risky), new ArrayList<>());
        assertThat(result.draft()).isNull();
        assertThat(result.closeDraft()).isTrue();
        assertThat(result.phase()).isEqualTo("CHAT");
    }

    @Test
    void partialExplicitDestinationInvalidatesBeneficiaryChoices() {
        var contacts = processor("new", "fill", Map.of(), Map.of());
        var first =
                contacts.process(
                        "demo-duplicate",
                        "a",
                        Map.of("type", "TEXT", "text", "chuyển mẹ tiền chợ"),
                        null,
                        null);
        assertThat(first.phase()).isEqualTo("NEED_SELECTION");
        var bank =
                processor(
                        "continue",
                        "fill",
                        Map.of("bank", List.of(candidate("VCB", "VCB", "text"))),
                        Map.of());
        var result =
                bank.process(
                        "demo-duplicate",
                        "b",
                        Map.of("type", "TEXT", "text", "VCB"),
                        first.draft(),
                        null);
        assertThat(result.phase()).isEqualTo("NEED_INFO");
        assertThat(result.blocks()).noneMatch(b -> "option_list".equals(b.get("type")));
        assertThat(Json.map(result.draft().get("target_bank")).get("code")).isEqualTo("970436");
    }

    @Test
    void negatedCancellationAndRecipientHuyNeverCloseDraft() {
        var p = processor("continue", "cancel", Map.of(), Map.of());
        var old = ready(p);
        for (String message :
                List.of("không hủy", "đừng hủy, chuyển mẹ 500k", "chuyển cho Huy 500k"))
            assertThat(
                            p.process(
                                            "demo-alice",
                                            "t",
                                            Map.of("type", "TEXT", "text", message),
                                            old,
                                            null)
                                    .draft())
                    .as(message)
                    .isNotNull();
        assertThat(
                        p.process(
                                        "demo-alice",
                                        "t",
                                        Map.of("type", "TEXT", "text", "hủy phiếu"),
                                        old,
                                        null)
                                .draft())
                .isNull();
    }

    @Test
    void unsupportedBankWarningRequiresBankEvidenceAndNeverClearsOnRejectedCandidate() {
        var p =
                processor(
                        "continue",
                        "correction",
                        Map.of("bank", List.of(candidate("Techcombank", "500k", "text"))),
                        Map.of());
        var old = ready(p);
        var result =
                p.process("demo-alice", "t", Map.of("type", "TEXT", "text", "500k"), old, null);
        assertThat(Json.map(result.draft().get("target_bank")).get("code")).isEqualTo("970436");
        assertThat(result.draft().get("beneficiary_name")).isEqualTo("NGUYEN THI LAN");
        assertThat(result.blocks())
                .noneMatch(b -> "DEMO-UNSUPPORTED-BANK".equals(b.get("tb_code")));
        var genuine =
                processor(
                        "continue",
                        "correction",
                        Map.of("bank", List.of(candidate("Techcombank", "Techcombank", "text"))),
                        Map.of());
        assertThat(
                        genuine.process(
                                        "demo-alice",
                                        "t",
                                        Map.of("type", "TEXT", "text", "đổi Techcombank"),
                                        old,
                                        null)
                                .draft()
                                .get("target_bank"))
                .isNull();
    }
}
