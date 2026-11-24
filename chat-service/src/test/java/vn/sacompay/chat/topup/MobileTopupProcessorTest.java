package vn.sacompay.chat.topup;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;

import vn.sacompay.chat.ai.dto.UnderstandResponse;
import vn.sacompay.chat.ai.dto.UnderstandResponse.Candidate;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.support.ApiException;

import java.util.*;

class MobileTopupProcessorTest {
    final MobileTopupProcessor processor = new MobileTopupProcessor(new Fixtures("sacompay"));

    Map<String, Object> text(String text) {
        return Map.of("type", "TEXT", "text", text);
    }

    Candidate candidate(Object value, String evidence) {
        return new Candidate(value, evidence, "text");
    }

    UnderstandResponse output(String change, Map<String, List<Candidate>> fields) {
        return new UnderstandResponse(
                1, "r", "mobile.topup", "continue", change, "vi", fields, null, null, null, null);
    }

    Map<String, Object> ready() {
        String text = "Nạp 50k cho số 0981234567";
        return processor
                .process(
                        "demo-alice",
                        text(text),
                        null,
                        output(
                                "fill",
                                Map.of(
                                        "phone_number", List.of(candidate("0981234567", text)),
                                        "amount", List.of(candidate(50000L, text)))))
                .draft();
    }

    @Test
    void fullSentenceCreatesAReviewAndKeepsLeadingZero() {
        var draft = ready();
        assertThat(draft.get("phone_number")).isEqualTo("0981234567");
        assertThat(draft.get("amount")).isEqualTo(50000L);
        assertThat(draft.get("total_amount")).isEqualTo(50000L);
        assertThat(draft.get("provider_code")).isEqualTo("VIETTEL");
        assertThat(draft.get("status")).isEqualTo("PENDING_CONFIRM");
        assertThat(draft).doesNotContainKeys("target_account", "target_bank");
    }

    @Test
    void fillsTheSameDraftInEitherOrder() {
        var first =
                processor.process(
                        "demo-alice",
                        text("Nạp cho 0981234567"),
                        null,
                        output(
                                "fill",
                                Map.of(
                                        "phone_number",
                                        List.of(candidate("0981234567", "0981234567")))));
        assertThat(first.phase()).isEqualTo("NEED_INFO");
        assertThat(first.blocks())
                .anyMatch(block -> "amount_suggestions".equals(block.get("type")));
        var second =
                processor.process(
                        "demo-alice",
                        text("50k"),
                        first.draft(),
                        output("fill", Map.of("amount", List.of(candidate(50000L, "50k")))));
        assertThat(second.phase()).isEqualTo("ENOUGH_INFO");
        assertThat(second.draft().get("draft_id")).isEqualTo(first.draft().get("draft_id"));
        var amountFirst =
                processor.process(
                        "demo-alice",
                        text("Nạp điện thoại 50k"),
                        null,
                        output("fill", Map.of("amount", List.of(candidate(50000L, "50k")))));
        var phoneLater =
                processor.process(
                        "demo-alice",
                        text("0981234567"),
                        amountFirst.draft(),
                        output(
                                "fill",
                                Map.of(
                                        "phone_number",
                                        List.of(candidate("0981234567", "0981234567")))));
        assertThat(phoneLater.phase()).isEqualTo("ENOUGH_INFO");
    }

    @Test
    void phoneDigitsCannotBecomeMoneyAndUnsupportedAmountsAreNotRounded() {
        var wrongAmount =
                processor.process(
                        "demo-alice",
                        text("0981234567"),
                        null,
                        output(
                                "fill",
                                Map.of(
                                        "phone_number",
                                        List.of(candidate("0981234567", "0981234567")),
                                        "amount",
                                        List.of(candidate(981234567L, "0981234567")))));
        assertThat(wrongAmount.draft().get("amount")).isNull();
        var unsupported =
                processor.process(
                        "demo-alice",
                        text("Nạp 70k cho 0981234567"),
                        null,
                        output(
                                "fill",
                                Map.of(
                                        "phone_number",
                                        List.of(candidate("0981234567", "0981234567")),
                                        "amount",
                                        List.of(candidate(70000L, "70k")))));
        assertThat(unsupported.draft().get("amount")).isNull();
        assertThat(unsupported.draft().get("phone_number")).isEqualTo("0981234567");
        assertThat(unsupported.phase()).isEqualTo("NEED_INFO");
    }

    @Test
    void correctionsAndCancellationNeverMutateTheOriginalSnapshot() {
        var original = ready();
        var changed =
                processor.process(
                        "demo-alice",
                        text("Đổi sang +84 91 234 5678"),
                        original,
                        output(
                                "correction",
                                Map.of(
                                        "phone_number",
                                        List.of(candidate("0912345678", "+84 91 234 5678")))));
        assertThat(changed.draft().get("phone_number")).isEqualTo("0912345678");
        assertThat(changed.draft().get("provider_code")).isEqualTo("VINAPHONE");
        assertThat(original.get("phone_number")).isEqualTo("0981234567");
        var cancel =
                processor.process(
                        "demo-alice",
                        text("Thôi hủy nạp tiền đi"),
                        changed.draft(),
                        output("cancel", Map.of()));
        assertThat(cancel.closeDraft()).isTrue();
        assertThat(cancel.draft()).isNull();
        assertThat(
                        processor
                                .process(
                                        "demo-alice",
                                        text("Đừng hủy"),
                                        original,
                                        output("cancel", Map.of()))
                                .closeDraft())
                .isFalse();
    }

    @Test
    void ambiguousPhonesAndUnverifiedEvidenceAreNeverSelected() {
        var ambiguous =
                processor.process(
                        "demo-alice",
                        text("Nạp 50k cho 0981234567 hoặc 0912345678"),
                        null,
                        output(
                                "fill",
                                Map.of(
                                        "phone_number",
                                        List.of(candidate("0981234567", "0981234567")))));
        assertThat(ambiguous.draft().get("phone_number")).isNull();
        var fabricated =
                processor.process(
                        "demo-alice",
                        text("Nạp 50k"),
                        null,
                        output(
                                "fill",
                                Map.of(
                                        "phone_number",
                                        List.of(candidate("0981234567", "0981234567")),
                                        "amount",
                                        List.of(candidate(500000L, "500k")))));
        assertThat(fabricated.draft().get("phone_number")).isNull();
        assertThat(fabricated.draft().get("amount")).isNull();
    }

    @Test
    void insufficientBalanceAndDailyLimitNeverProduceAReadyDraft() {
        var lowBalance =
                new MobileTopupProcessor(
                        new Fixtures("sacompay") {
                            @Override
                            public List<Map<String, Object>> sources(String owner) {
                                return List.of(
                                        Map.of(
                                                "ref",
                                                "source-demo",
                                                "display",
                                                "Low balance",
                                                "balance",
                                                20000L));
                            }
                        });
        String text = "Nạp 50k cho 0981234567";
        var out =
                output(
                        "fill",
                        Map.of(
                                "phone_number",
                                List.of(candidate("0981234567", "0981234567")),
                                "amount",
                                List.of(candidate(50000L, "50k"))));
        assertThat(lowBalance.process("demo-alice", text(text), null, out).phase())
                .isEqualTo("NEED_EDIT");
        assertThat(processor.process("demo-bob", text(text), null, out).phase())
                .isEqualTo("NEED_EDIT");
    }

    @Test
    void editActionsAreScopedToTopupFieldsAndTheCurrentVersion() {
        var previous = ready();
        var action =
                new LinkedHashMap<String, Object>(
                        Map.of(
                                "type",
                                "EDIT_DRAFT",
                                "draft_id",
                                previous.get("draft_id"),
                                "version",
                                previous.get("version"),
                                "changes",
                                Map.of("amount", 100000)));
        var changed =
                processor.process(
                        "demo-alice", Map.of("type", "ACTION", "action", action), previous, null);
        assertThat(changed.draft().get("amount")).isEqualTo(100000L);
        action.put("changes", Map.of("bank_code", "VCB"));
        assertThatThrownBy(
                        () ->
                                processor.process(
                                        "demo-alice",
                                        Map.of("type", "ACTION", "action", action),
                                        previous,
                                        null))
                .isInstanceOf(ApiException.class);
        action.put("changes", Map.of("amount", 100000));
        action.put("version", 999);
        assertThatThrownBy(
                        () ->
                                processor.process(
                                        "demo-alice",
                                        Map.of("type", "ACTION", "action", action),
                                        previous,
                                        null))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void invalidOrRejectedCorrectionsCannotLeaveOldDetailsReady() {
        for (String value :
                List.of("đổi thành 20k hoặc 100k", "đổi thành -50k", "sai số tiền 50k")) {
            var result =
                    processor.process(
                            "demo-alice",
                            text(value),
                            ready(),
                            output(
                                    "correction",
                                    Map.of("amount", List.of(candidate(50000L, "50k")))));
            assertThat(result.draft().get("amount")).as(value).isNull();
            assertThat(result.phase()).isEqualTo("NEED_INFO");
        }
        var invalidPhone =
                processor.process(
                        "demo-alice",
                        text("Đổi sang 09812345"),
                        ready(),
                        output(
                                "correction",
                                Map.of(
                                        "phone_number",
                                        List.of(candidate("09812345", "09812345")))));
        assertThat(invalidPhone.draft().get("phone_number")).isNull();
        var truncated =
                processor.process(
                        "demo-alice",
                        text("Nạp 50k cho 09812345678"),
                        null,
                        output(
                                "fill",
                                Map.of(
                                        "phone_number",
                                        List.of(candidate("0981234567", "0981234567")))));
        assertThat(truncated.draft().get("phone_number")).isNull();
    }
}
