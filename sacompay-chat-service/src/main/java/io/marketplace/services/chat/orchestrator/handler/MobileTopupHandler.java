package io.marketplace.services.chat.orchestrator.handler;

import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.feature.topup.model.MobileTopupDraft;
import io.marketplace.services.chat.feature.topup.service.MobileTopupProcessor;
import io.marketplace.services.chat.model.ProcessedTurn;
import io.marketplace.services.chat.orchestrator.ConversationAction;
import io.marketplace.services.chat.orchestrator.intent.IntentContext;

import lombok.RequiredArgsConstructor;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(1)
@RequiredArgsConstructor
public final class MobileTopupHandler implements ConversationHandler {
    private final MobileTopupProcessor processor;

    public String intent() {
        return TaskType.TOPUP.code();
    }

    public TaskType draftType() {
        return TaskType.TOPUP;
    }

    public ProcessedTurn handle(IntentContext context) {
        return processor.process(
                context.customerId(),
                context.message(),
                context.decision().action() == ConversationAction.UPDATE_DRAFT
                                && context.previousDraft() instanceof MobileTopupDraft draft
                        ? draft
                        : null,
                context.analysis());
    }
}
