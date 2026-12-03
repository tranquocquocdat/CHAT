package io.marketplace.services.chat.service;

import io.marketplace.services.chat.common.constant.AiContract;
import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.model.ProcessedTurn;
import io.marketplace.services.chat.model.TaskDraft;
import io.marketplace.services.chat.model.ai.response.UnderstandResponse;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.model.topup.MobileTopupDraft;
import io.marketplace.services.chat.model.transfer.TransferDraftState;
import io.marketplace.services.chat.service.client.ai.AiClient;
import io.marketplace.services.chat.service.topup.MobileTopupProcessor;
import io.marketplace.services.chat.service.transfer.TransferProcessor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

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
            return new ProcessedTurn(previous, messages.getMessage("ai.analysis_failed"));
        var output = answer.body();
        if (output.promptAttack())
            return new ProcessedTurn(previous, messages.getMessage("ai.prompt_attack"));
        if (input.getImage() != null && !AiContract.IMAGE_OK.equals(output.imageStatus()))
            return new ProcessedTurn(previous, messages.getMessage("service.image_after_failures"));
        TaskType type = type(output.intent());
        if (type == null)
            return new ProcessedTurn(previous, messages.getMessage("greeting.welcome"));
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
            UnderstandResponse output) {
        return switch (type) {
            case TRANSFER ->
                    transfer.process(
                            customerId,
                            input,
                            previous instanceof TransferDraftState draft ? draft : null,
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
