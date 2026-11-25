package vn.sacompay.chat.topup;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

import vn.sacompay.chat.ai.dto.UnderstandResponse;
import vn.sacompay.chat.ai.dto.UnderstandResponse.Candidate;
import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.model.*;
import vn.sacompay.chat.support.ApiException;
import vn.sacompay.chat.support.ChatPhase;

import java.util.*;

class MobileTopupProcessorTest {
    final TestTopupProcessor processor = new TestTopupProcessor(new Fixtures("sacompay"));

    record Result(
            MobileTopupDraft draft, ChatPhase phase, List<ChatBlock> blocks, boolean closeDraft) {}

    static final class TestTopupProcessor extends MobileTopupProcessor {
        TestTopupProcessor(Fixtures fixtures) {
            super(fixtures);
        }

        Result process(
                String owner,
                Map<String, Object> input,
                MobileTopupDraft previous,
                UnderstandResponse output) {
            var message = new ObjectMapper().convertValue(input, MessageRequest.class);
            var result = super.process(owner, message, previous, output);
            return new Result(
                    (MobileTopupDraft) result.draft(),
                    result.phase(),
                    result.blocks(),
                    result.closeDraft());
        }
    }

    Map<String, Object> text(String text) {
        return Map.of("type", "TEXT", "text", text);
    }

    Candidate<?> candidate(Object value, String evidence) {
        return new Candidate<>(value, evidence, "text");
    }

    UnderstandResponse output(String change, Map<String, List<Candidate<?>>> fields) {
        var typed = UnderstandResponse.CandidateFields.empty();
        for (var entry : fields.entrySet()) typed = typed.with(entry.getKey(), entry.getValue());
        return new UnderstandResponse(
                1, "r", "mobile.topup", "continue", change, "vi", typed, null, null, null, null);
    }

    MobileTopupDraft ready() {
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
        assertThat(draft.phoneNumber()).isEqualTo("0981234567");
        assertThat(draft.amount()).isEqualTo(50000L);
        assertThat(draft.totalAmount()).isEqualTo(50000L);
        assertThat(draft.providerCode()).isEqualTo("VIETTEL");
        assertThat(draft.status()).isEqualTo("PENDING_CONFIRM");
        assertThat(new ObjectMapper().valueToTree(draft).toString())
                .doesNotContain("target_account", "target_bank");
    }

    @Test
    void noOpEditKeepsTheSamePersistedTopupState() {
        var previous = ready();
        var result =
                processor.process(
                        "demo-alice",
                        Map.of(
                                "type",
                                "ACTION",
                                "action",
                                Map.of(
                                        "type",
                                        "EDIT_DRAFT",
                                        "draft_id",
                                        previous.draftId(),
                                        "version",
                                        previous.version(),
                                        "changes",
                                        Map.of("amount", previous.amount()))),
                        previous,
                        null);
        assertThat(result.draft()).isEqualTo(previous).isNotSameAs(previous);
        result.draft().progress().lastQuestion("Changed copy");
        assertThat(previous.progress().lastQuestion()).isNotEqualTo("Changed copy");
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
        assertThat(first.phase()).isEqualTo(ChatPhase.NEED_INFO);
        assertThat(first.blocks()).anyMatch(block -> "amount_suggestions".equals(block.type()));
        var second =
                processor.process(
                        "demo-alice",
                        text("50k"),
                        first.draft(),
                        output("fill", Map.of("amount", List.of(candidate(50000L, "50k")))));
        assertThat(second.phase()).isEqualTo(ChatPhase.ENOUGH_INFO);
        assertThat(second.draft().draftId()).isEqualTo(first.draft().draftId());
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
        assertThat(phoneLater.phase()).isEqualTo(ChatPhase.ENOUGH_INFO);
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
        assertThat(wrongAmount.draft().amount()).isNull();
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
        assertThat(unsupported.draft().amount()).isNull();
        assertThat(unsupported.draft().phoneNumber()).isEqualTo("0981234567");
        assertThat(unsupported.phase()).isEqualTo(ChatPhase.NEED_INFO);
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
        assertThat(changed.draft().phoneNumber()).isEqualTo("0912345678");
        assertThat(changed.draft().providerCode()).isEqualTo("VINAPHONE");
        assertThat(original.phoneNumber()).isEqualTo("0981234567");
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
        assertThat(ambiguous.draft().phoneNumber()).isNull();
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
        assertThat(fabricated.draft().phoneNumber()).isNull();
        assertThat(fabricated.draft().amount()).isNull();
    }

    @Test
    void insufficientBalanceAndDailyLimitNeverProduceAReadyDraft() {
        var lowBalance =
                new TestTopupProcessor(
                        new Fixtures("sacompay") {
                            @Override
                            public List<SourceAccountOption> sources(String owner) {
                                return List.of(
                                        new SourceAccountOption(
                                                "source-demo", "Low balance", 20000L));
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
                .isEqualTo(ChatPhase.NEED_EDIT);
        assertThat(processor.process("demo-bob", text(text), null, out).phase())
                .isEqualTo(ChatPhase.NEED_EDIT);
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
                                previous.draftId(),
                                "version",
                                previous.version(),
                                "changes",
                                Map.of("amount", 100000)));
        var changed =
                processor.process(
                        "demo-alice", Map.of("type", "ACTION", "action", action), previous, null);
        assertThat(changed.draft().amount()).isEqualTo(100000L);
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
            assertThat(result.draft().amount()).as(value).isNull();
            assertThat(result.phase()).isEqualTo(ChatPhase.NEED_INFO);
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
        assertThat(invalidPhone.draft().phoneNumber()).isNull();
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
        assertThat(truncated.draft().phoneNumber()).isNull();
    }
}
