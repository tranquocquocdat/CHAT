package vn.sacompay.chat.application;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import vn.sacompay.chat.ai.AiClient;
import vn.sacompay.chat.ai.AiContract;
import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.media.VietQrDecoder;
import vn.sacompay.chat.message.ChatCopy;
import vn.sacompay.chat.model.TaskDraft;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.support.ChatProtocol;
import vn.sacompay.chat.support.DraftStatus;
import vn.sacompay.chat.support.NoticeCode;
import vn.sacompay.chat.topup.MobileTopupDraft;
import vn.sacompay.chat.topup.MobileTopupProcessor;
import vn.sacompay.chat.transfer.*;

import java.util.*;

/** Calls AI once, then dispatches a typed task; never executes a payment. */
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
            MessageRequest input,
            TaskDraft previous,
            VietQrDecoder.Decoded qr) {
        TaskType current = TaskType.fromDraft(previous);
        TransferDraft transferDraft = previous instanceof TransferDraft value ? value : null;
        MobileTopupDraft topupDraft = previous instanceof MobileTopupDraft value ? value : null;
        if (input.type() == MessageType.ACTION)
            return current == TaskType.TOPUP
                    ? topup.process(owner, input, topupDraft, null)
                    : transfer.process(owner, input, transferDraft, qr, null);

        AiClient.Answer answer = ai.understand(turn, input, previous, qr);
        if (answer.failed()) {
            if (qr != null && current == TaskType.TOPUP)
                return replacementOrCurrent(
                        previous, transfer.process(owner, input, null, qr, answer));
            if (previous == null || current == TaskType.TRANSFER)
                return transfer.process(owner, input, transferDraft, qr, answer);
            return render(
                    previous,
                    List.of(
                            ChatCopy.notice(
                                    input.image() == null ? NoticeCode.TB_94 : NoticeCode.TB_12,
                                    ChatProtocol.LEVEL_WARNING)));
        }

        var output = answer.body();
        String text = Objects.toString(input.text(), "");
        String intent = output.intent();
        boolean topupRequest =
                Fixtures.normalize(text).matches("^(?:sami[, ]+)?(?:toi muon |giup toi )?nap\\b.*");
        boolean topupIntent = TaskType.TOPUP.code().equals(intent);
        boolean mixedTasks =
                output.secondary().stream()
                        .anyMatch(
                                s ->
                                        Set.of(TaskType.TRANSFER.code(), TaskType.TOPUP.code())
                                                        .contains(s.intent())
                                                && !Objects.equals(s.intent(), intent));
        if ((topupRequest && TaskType.TRANSFER.code().equals(intent))
                || mixedTasks
                || (previous == null
                        && qr == null
                        && input.image() == null
                        && AmountParser.parse(text).isPresent()))
            return clarification(
                    previous, "Bạn muốn chuyển tiền hay nạp điện thoại? Hãy gửi từng yêu cầu một.");
        if (topupIntent && output.promptAttack())
            return clarification(
                    previous, "Không thể xử lý nội dung này. Bạn hãy nhập lại yêu cầu nạp tiền.");
        if (qr != null && current == TaskType.TOPUP && !topupIntent)
            return replacementOrCurrent(previous, transfer.process(owner, input, null, qr, answer));
        if (!topupIntent && !TaskType.TRANSFER.code().equals(intent)) {
            if (current == TaskType.TOPUP)
                return clarification(
                        previous,
                        "Phiếu nạp tiền được giữ nguyên. Bạn muốn bổ sung thông tin nào?");
            return transfer.process(owner, input, transferDraft, qr, answer);
        }

        TaskType next = topupIntent ? TaskType.TOPUP : TaskType.TRANSFER;
        boolean switching = previous != null && current != next;
        if (switching) {
            if (AiContract.CHANGE_CANCEL.equals(output.change_type()))
                return clarification(
                        previous,
                        "Yêu cầu hủy không khớp loại phiếu hiện tại. Bạn muốn hủy phiếu nào?");
            boolean explicit =
                    qr != null
                            || (topupIntent
                                    ? topupRequest
                                    : Fixtures.normalize(text).matches("(?s).*\\bchuyen\\b.*"));
            if (!explicit)
                return clarification(
                        previous,
                        "Bạn muốn tiếp tục phiếu hiện tại hay đổi nghiệp vụ? Hãy nêu rõ yêu cầu.");
            output = output.startingTask();
            answer = new AiClient.Answer(output, null);
        }
        ProcessedTurn result =
                topupIntent
                        ? topup.process(owner, input, switching ? null : topupDraft, output)
                        : transfer.process(
                                owner, input, switching ? null : transferDraft, qr, answer);
        if (switching && result.draft() == null)
            return clarification(
                    previous,
                    "Chưa tạo được phiếu mới. Phiếu hiện tại được giữ nguyên; bạn hãy nhập lại yêu cầu.");
        return previous != null
                        && result.draft() != null
                        && !previous.draftId().equals(result.draft().draftId())
                ? result.closingPrevious()
                : result;
    }

    public void validateEdit(String owner, DraftChanges changes) {
        DraftActions.validateChanges(changes);
        if (changes.bankCode() != null && fixtures.bankCode(changes.bankCode()) == null)
            throw ApiException.bad("Ngân hàng không được hỗ trợ.");
        if (changes.sourceAccountRef() != null
                && fixtures.source(owner, changes.sourceAccountRef()) == null)
            throw ApiException.bad("Tài khoản nguồn không hợp lệ.");
    }

    public ProcessedTurn render(TaskDraft previous, List<ChatBlock> notices) {
        if (previous == null || previous instanceof TransferDraft)
            return transfer.render((TransferDraft) previous, notices);
        var blocks = new ArrayList<>(notices);
        blocks.add(ChatBlock.draft(previous));
        return new ProcessedTurn(previous, previous.progress().phase(), blocks);
    }

    public ProcessedTurn failed(TaskDraft previous, boolean image) {
        var blocks = new ArrayList<ChatBlock>();
        blocks.add(
                new ChatBlock.Notice(
                        ChatCopy.local(
                                "Không thể xử lý lượt này. Các dữ liệu đã lưu được giữ lại; hãy gửi tin mới.",
                                "This turn could not be processed. Saved details are unchanged; please send a new message."),
                        null,
                        NoticeCode.PROCESSING_ERROR,
                        null));
        if (previous != null) blocks.add(ChatBlock.draft(previous));
        ChatPhase phase =
                previous == null
                        ? ChatPhase.CHAT
                        : DraftStatus.PENDING_CONFIRM.name().equals(previous.status())
                                ? ChatPhase.ENOUGH_INFO
                                : previous.progress().phase();
        return new ProcessedTurn(previous, phase, blocks, false, image);
    }

    private ProcessedTurn replacementOrCurrent(TaskDraft previous, ProcessedTurn replacement) {
        return replacement.draft() != null
                ? replacement.closingPrevious()
                : render(previous, replacement.blocks());
    }

    private ProcessedTurn clarification(TaskDraft previous, String text) {
        var shown = render(previous, List.of(new ChatBlock.Text(text, null)));
        return new ProcessedTurn(shown.draft(), ChatPhase.CHAT, shown.blocks());
    }
}
