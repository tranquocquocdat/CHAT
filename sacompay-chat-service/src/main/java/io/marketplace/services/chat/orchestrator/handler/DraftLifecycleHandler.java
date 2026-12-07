package io.marketplace.services.chat.orchestrator.handler;

import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.feature.shared.ProcessedTurn;
import io.marketplace.services.chat.orchestrator.intent.IntentContext;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

/** Shared KEEP/CANCEL actions; not an AI intent and never registered in intents_enabled. */
@Component
@RequiredArgsConstructor
public class DraftLifecycleHandler {
    private final MessageService messages;

    public ProcessedTurn handle(IntentContext context) {
        var decision = context.decision();
        String text = messages.getMessage(decision.replyKey());
        return switch (decision.action()) {
            case KEEP_DRAFT ->
                    ProcessedTurn.builder().draft(context.previousDraft()).text(text).build();
            case CANCEL_DRAFT ->
                    ProcessedTurn.builder().draft(null).text(text).closeDraft(true).build();
            default -> throw new IllegalArgumentException("Not a draft lifecycle action");
        };
    }
}
