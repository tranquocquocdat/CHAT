package io.marketplace.services.chat.orchestrator;

import io.marketplace.services.chat.common.constant.AiContract;
import io.marketplace.services.chat.orchestrator.handler.ConversationHandler;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public final class ConversationHandlerRegistry {
    private final Map<String, ConversationHandler> handlersByIntent;
    private final List<String> enabledIntents;

    public ConversationHandlerRegistry(List<ConversationHandler> handlers) {
        LinkedHashMap<String, ConversationHandler> index =
                new LinkedHashMap<String, ConversationHandler>();
        for (ConversationHandler handler : handlers) {
            String intent = handler.intent();
            if (intent == null || intent.isBlank() || index.putIfAbsent(intent, handler) != null) {
                throw new IllegalArgumentException("Each intent must have exactly one handler");
            }
        }
        this.handlersByIntent = Collections.unmodifiableMap(index);
        ArrayList<String> intents = new ArrayList<>(index.keySet());
        if (!index.containsKey(AiContract.INTENT_UNKNOWN)) {
            intents.add(AiContract.INTENT_UNKNOWN);
        }
        this.enabledIntents = List.copyOf(intents);
    }

    public Optional<ConversationHandler> find(String intent) {
        return Optional.ofNullable(handlersByIntent.get(intent));
    }

    public List<String> enabledIntents() {
        return enabledIntents;
    }
}
