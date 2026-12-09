package io.marketplace.services.chat.orchestrator.handler;

import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.feature.shared.ProcessedTurn;
import io.marketplace.services.chat.orchestrator.ConversationDecision;
import io.marketplace.services.chat.orchestrator.intent.IntentContext;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class DraftLifecycleHandler {
    private final MessageService messageService;

    public ProcessedTurn handle(IntentContext context) {
        ConversationDecision decision = context.decision();
        String text = messageService.getMessage(decision.replyKey());
        return switch (decision.action()) {
            case KEEP_DRAFT ->
                    ProcessedTurn.builder().draft(context.previousDraft()).text(text).build();
            case CANCEL_DRAFT ->
                    ProcessedTurn.builder().draft(null).text(text).closeDraft(true).build();
            default -> throw new IllegalArgumentException("Not a draft lifecycle action");
        };
    }
}
