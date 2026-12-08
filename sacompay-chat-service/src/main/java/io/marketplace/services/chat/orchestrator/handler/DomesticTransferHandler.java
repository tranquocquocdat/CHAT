package io.marketplace.services.chat.orchestrator.handler;

import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.feature.shared.ProcessedTurn;
import io.marketplace.services.chat.feature.transfer.TransferDraftState;
import io.marketplace.services.chat.feature.transfer.TransferProcessor;
import io.marketplace.services.chat.orchestrator.ConversationAction;
import io.marketplace.services.chat.orchestrator.intent.IntentContext;

import lombok.RequiredArgsConstructor;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(0)
@RequiredArgsConstructor
public final class DomesticTransferHandler implements ConversationHandler {
    private final TransferProcessor transferProcessor;

    public String intent() {
        return TaskType.TRANSFER.code();
    }

    public TaskType draftType() {
        return TaskType.TRANSFER;
    }

    public ProcessedTurn handle(IntentContext context) {
        return transferProcessor.process(
                context.customerId(),
                context.message(),
                context.decision().action() == ConversationAction.UPDATE_DRAFT
                                && context.previousDraft() instanceof TransferDraftState draft
                        ? draft
                        : null,
                context.analysis());
    }
}
