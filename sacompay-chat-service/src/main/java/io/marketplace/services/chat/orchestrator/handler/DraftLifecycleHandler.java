package io.marketplace.services.chat.orchestrator.handler;

import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.model.ProcessedTurn;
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
            case KEEP_DRAFT -> new ProcessedTurn(context.previousDraft(), text);
            case CANCEL_DRAFT -> new ProcessedTurn(null, text, true);
            default -> throw new IllegalArgumentException("Not a draft lifecycle action");
        };
    }
}
