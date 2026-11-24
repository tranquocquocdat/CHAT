package vn.sacompay.chat.application;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import vn.sacompay.chat.ai.AiClient;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.media.VietQrDecoder;
import vn.sacompay.chat.message.ChatCopy;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.topup.MobileTopupProcessor;
import vn.sacompay.chat.transfer.AmountParser;
import vn.sacompay.chat.transfer.DraftActions;
import vn.sacompay.chat.transfer.TransferProcessor;

import java.util.*;

/** One AI call followed by explicit task dispatch; no payment execution. */
@Component
@RequiredArgsConstructor
public class ChatTurnProcessor {
    private final Fixtures fixtures;
    private final AiClient ai;
    private final TransferProcessor transfer;
    private final MobileTopupProcessor topup;

    public ProcessedTurn process(
            String owner,
            String turn,
            Map<String, Object> input,
            Map<String, Object> previous,
            VietQrDecoder.Decoded qr) {
        TaskType current = TaskType.fromDraft(previous);
        if ("ACTION".equals(input.get("type"))) {
            return current == TaskType.TOPUP
                    ? topup.process(owner, input, previous, null)
                    : transfer.process(owner, input, previous, qr, null);
        }
        AiClient.Answer answer = ai.understand(turn, input, previous, qr);
        if (answer.failed()) {
            if (qr != null && current == TaskType.TOPUP) {
                var replacement = transfer.process(owner, input, null, qr, answer);
                return previous != null && replacement.draft() != null
                        ? replacement.closingPrevious()
                        : replacement;
            }
            if (previous == null || current == TaskType.TRANSFER)
                return transfer.process(owner, input, previous, qr, answer);
            return render(
                    previous,
                    new ArrayList<>(
                            List.of(
                                    ChatCopy.notice(
                                            input.get("image") == null ? "TB-94" : "TB-12",
                                            "warning"))));
        }
        var output = answer.body();
        String intent = output.intent();
        String text = Objects.toString(input.get("text"), "");
        boolean topupRequest =
                Fixtures.normalize(text).matches("^(?:sami[, ]+)?(?:toi muon |giup toi )?nap\\b.*");
        boolean topupIntent = "mobile.topup".equals(output.intent());
        if ((topupRequest && "transfer.domestic".equals(output.intent()))
                || (previous == null
                        && qr == null
                        && input.get("image") == null
                        && AmountParser.parse(text).isPresent())
                || output.secondary().stream()
                        .anyMatch(
                                s ->
                                        Set.of("transfer.domestic", "mobile.topup")
                                                        .contains(s.intent())
                                                && !Objects.equals(s.intent(), intent))) {
            return clarification(
                    previous, "Bạn muốn chuyển tiền hay nạp điện thoại? Hãy gửi từng yêu cầu một.");
        }
        if (topupIntent && output.promptAttack())
            return clarification(
                    previous, "Không thể xử lý nội dung này. Bạn hãy nhập lại yêu cầu nạp tiền.");
        if (qr != null && current == TaskType.TOPUP && !topupIntent) {
            var replacement = transfer.process(owner, input, null, qr, answer);
            return replacement.draft() != null
                    ? replacement.closingPrevious()
                    : render(previous, replacement.blocks());
        }
        if (!topupIntent && !"transfer.domestic".equals(output.intent())) {
            if (current == TaskType.TOPUP)
                return clarification(
                        previous,
                        "Phiếu nạp tiền được giữ nguyên. Bạn muốn bổ sung thông tin nào?");
            return transfer.process(owner, input, previous, qr, answer);
        }
        TaskType next = topupIntent ? TaskType.TOPUP : TaskType.TRANSFER;
        if (previous != null && current != next && "cancel".equals(output.change_type()))
            return clarification(
                    previous,
                    "Yêu cầu hủy không khớp loại phiếu hiện tại. Bạn muốn hủy phiếu nào?");
        if (previous != null && current != next) {
            boolean explicit =
                    qr != null
                            || (next == TaskType.TOPUP
                                    ? topupRequest
                                    : Fixtures.normalize(text).matches("(?s).*\\bchuyen\\b.*"));
            if (!explicit)
                return clarification(
                        previous,
                        "Bạn muốn tiếp tục phiếu hiện tại hay đổi nghiệp vụ? Hãy nêu rõ yêu cầu.");
            output = output.startingTask();
            answer = new AiClient.Answer(output, null);
        }
        Map<String, Object> active = current == next ? previous : null;
        ProcessedTurn result =
                topupIntent
                        ? topup.process(owner, input, active, output)
                        : transfer.process(owner, input, active, qr, answer);
        if (previous != null && current != next && result.draft() == null)
            return clarification(
                    previous,
                    "Chưa tạo được phiếu mới. Phiếu hiện tại được giữ nguyên; bạn hãy nhập lại yêu cầu.");
        if (previous != null
                && result.draft() != null
                && !Objects.equals(previous.get("draft_id"), result.draft().get("draft_id")))
            return result.closingPrevious();
        return result;
    }

    public void validateEdit(String owner, Map<String, Object> changes) {
        DraftActions.validateChanges(changes);
        if (changes.containsKey("bank_code")
                && fixtures.bankCode((String) changes.get("bank_code")) == null)
            throw ApiException.bad("Ngân hàng không được hỗ trợ.");
        if (changes.containsKey("source_account_ref")
                && fixtures.source(owner, (String) changes.get("source_account_ref")) == null)
            throw ApiException.bad("Tài khoản nguồn không hợp lệ.");
    }

    public ProcessedTurn render(Map<String, Object> previous, List<Map<String, Object>> notices) {
        if (previous == null || TaskType.fromDraft(previous) == TaskType.TRANSFER)
            return transfer.render(previous, notices);
        var blocks = new ArrayList<>(notices);
        blocks.add(Map.of("type", "topup_draft", "draft", new LinkedHashMap<>(previous)));
        return new ProcessedTurn(
                previous, Objects.toString(previous.get("_phase"), "NEED_INFO"), blocks);
    }

    public ProcessedTurn failed(Map<String, Object> previous, boolean image) {
        var blocks = new ArrayList<Map<String, Object>>();
        blocks.add(
                Map.of(
                        "type",
                        "notice",
                        "code",
                        "PROCESSING_ERROR",
                        "content",
                        ChatCopy.local(
                                "Không thể xử lý lượt này. Các dữ liệu đã lưu được giữ lại; hãy gửi tin mới.",
                                "This turn could not be processed. Saved details are unchanged; please send a new message.")));
        if (previous != null)
            blocks.add(
                    Map.of(
                            "type",
                            TaskType.fromDraft(previous) == TaskType.TOPUP
                                    ? "topup_draft"
                                    : "transfer_draft",
                            "draft",
                            new LinkedHashMap<>(previous)));
        String phase =
                previous == null
                        ? "CHAT"
                        : Objects.toString(
                                previous.get("_phase"),
                                "PENDING_CONFIRM".equals(previous.get("status"))
                                        ? "ENOUGH_INFO"
                                        : "NEED_INFO");
        return new ProcessedTurn(previous, phase, blocks, false, image);
    }

    private ProcessedTurn clarification(Map<String, Object> previous, String text) {
        var shown = render(previous, List.of(Map.of("type", "text", "content", text)));
        return new ProcessedTurn(shown.draft(), "CHAT", shown.blocks());
    }
}
