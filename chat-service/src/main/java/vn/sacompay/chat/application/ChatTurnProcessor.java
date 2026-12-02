package vn.sacompay.chat.application;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import vn.sacompay.chat.ai.*;
import vn.sacompay.chat.generated.model.MessageRequest;
import vn.sacompay.chat.api.request.*;
import vn.sacompay.chat.support.TextValues;
import vn.sacompay.chat.model.TaskDraft;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.transfer.*;
import vn.sacompay.chat.topup.*;

/** One AI call for each accepted text/image message. */
@Component
public class ChatTurnProcessor {
    private final AiClient ai;
    private final TransferProcessor transfer;
    private final MobileTopupProcessor topup;
    private MessageService messages;

    @Autowired
    public ChatTurnProcessor(
            AiClient ai,
            TransferProcessor transfer,
            MobileTopupProcessor topup,
            MessageService messages) {
        this.ai = ai;
        this.transfer = transfer;
        this.topup = topup;
        this.messages = messages;
    }

    public ProcessedTurn process(
            String customerId, String turn, MessageRequest input, TaskDraft previous) {
        var answer = ai.understand(turn, input, previous);
        if (answer.failed())
            return new ProcessedTurn(
                    previous, "Chưa phân tích được yêu cầu. Bạn hãy thử lại bằng tin nhắn mới.");
        var output = answer.body();
        if (output.promptAttack())
            return new ProcessedTurn(
                    previous, "Bạn hãy nhập lại yêu cầu chuyển tiền hoặc nạp điện thoại.");
        if (input.getImage() != null && !AiContract.IMAGE_OK.equals(output.imageStatus()))
            return new ProcessedTurn(
                    previous,
                    "Chưa đọc được ảnh. Bạn hãy gửi ảnh rõ hơn hoặc nhập thông tin bằng tin nhắn.");
        TaskType type = type(output.intent());
        if (type == null)
            return new ProcessedTurn(previous, "Bạn muốn chuyển tiền hay nạp điện thoại?");
        if (AiContract.CHANGE_CANCEL.equals(output.change_type())) {
            if (previous != null && previous.taskType() != type)
                return new ProcessedTurn(previous, messages.getMessage("transfer.cancel"));
            return new ProcessedTurn(null, messages.getMessage("transfer.cancelled"), true);
        }
        if (AiContract.RELATION_OTHER.equals(output.relation())
                || AiContract.CHANGE_NONE.equals(output.change_type()))
            return new ProcessedTurn(previous, messages.getMessage("validation.missing_info"));
        var result = dispatch(type, customerId, input, previous, output);
        if (previous != null
                && result.draft() != null
                && !previous.draftId().equals(result.draft().draftId()))
            return result.closingPrevious();
        return result;
    }

    private ProcessedTurn dispatch(
            TaskType type,
            String customerId,
            MessageRequest input,
            TaskDraft previous,
            vn.sacompay.chat.ai.dto.UnderstandResponse output) {
        return switch (type) {
            case TRANSFER ->
                    transfer.process(
                            customerId,
                            input,
                            previous instanceof TransferDraft draft ? draft : null,
                            output);
            case TOPUP ->
                    topup.process(
                            customerId,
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
}
