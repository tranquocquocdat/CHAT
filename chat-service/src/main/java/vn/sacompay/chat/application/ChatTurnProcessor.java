package vn.sacompay.chat.application;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.sacompay.chat.ai.*;
import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.banking.BankingData;
import vn.sacompay.chat.support.TextValues;
import vn.sacompay.chat.model.TaskDraft;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.transfer.*;
import vn.sacompay.chat.topup.*;

/** One AI call for text/image, or one local form edit. */
@Component
@RequiredArgsConstructor
public class ChatTurnProcessor {
    private final BankingData banking;
    private final AiClient ai;
    private final TransferProcessor transfer;
    private final MobileTopupProcessor topup;

    public ProcessedTurn process(
            String owner, String turn, MessageRequest input, TaskDraft previous) {
        if (input.type() == MessageType.ACTION)
            return dispatch(previous.taskType(), owner, input, previous, null);
        var answer = ai.understand(turn, input, previous);
        if (answer.failed())
            return new ProcessedTurn(
                    previous, "Chưa phân tích được yêu cầu. Bạn hãy thử lại bằng tin nhắn mới.");
        var output = answer.body();
        if (output.promptAttack())
            return new ProcessedTurn(
                    previous, "Bạn hãy nhập lại yêu cầu chuyển tiền hoặc nạp điện thoại.");
        if (input.image() != null && !AiContract.IMAGE_OK.equals(output.imageStatus()))
            return new ProcessedTurn(
                    previous,
                    "Chưa đọc được ảnh. Bạn hãy gửi ảnh rõ hơn hoặc nhập thông tin bằng tin nhắn.");
        TaskType type = type(output.intent());
        if (type == null)
            return new ProcessedTurn(previous, "Bạn muốn chuyển tiền hay nạp điện thoại?");
        if (AiContract.CHANGE_CANCEL.equals(output.change_type())) {
            if (previous != null && previous.taskType() != type)
                return new ProcessedTurn(previous, "Bạn hãy nêu rõ phiếu muốn hủy.");
            return new ProcessedTurn(null, "Đã hủy phiếu. Bạn có thể nhập yêu cầu mới.", true);
        }
        if (AiContract.RELATION_OTHER.equals(output.relation())
                || AiContract.CHANGE_NONE.equals(output.change_type()))
            return new ProcessedTurn(previous, "Bạn hãy nhập thông tin cần bổ sung.");
        var result = dispatch(type, owner, input, previous, output);
        if (previous != null
                && result.draft() != null
                && !previous.draftId().equals(result.draft().draftId()))
            return result.closingPrevious();
        return result;
    }

    private ProcessedTurn dispatch(
            TaskType type,
            String owner,
            MessageRequest input,
            TaskDraft previous,
            vn.sacompay.chat.ai.dto.UnderstandResponse output) {
        return switch (type) {
            case TRANSFER ->
                    transfer.process(
                            owner,
                            input,
                            previous instanceof TransferDraft draft ? draft : null,
                            output);
            case TOPUP ->
                    topup.process(
                            owner,
                            input,
                            previous instanceof MobileTopupDraft draft ? draft : null,
                            output);
        };
    }

    private static TaskType type(String intent) {
        if (TaskType.TRANSFER.code().equals(intent)) return TaskType.TRANSFER;
        if (TaskType.TOPUP.code().equals(intent)) return TaskType.TOPUP;
        return null;
    }

    public void validateEdit(String owner, DraftChanges changes) {
        DraftActions.validateChanges(changes);
        if (changes.bankCode() != null && banking.bankCode(changes.bankCode()) == null)
            throw ApiException.bad("Ngân hàng không được hỗ trợ.");
        if (changes.sourceAccountRef() != null
                && banking.source(owner, changes.sourceAccountRef()) == null)
            throw ApiException.bad("Tài khoản nguồn không hợp lệ.");
    }
}
