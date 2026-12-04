package io.marketplace.services.chat.orchestrator;

import io.marketplace.services.chat.common.constant.AiContract;
import io.marketplace.services.chat.orchestrator.handler.ConversationHandler;

import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

@Component
public final class ConversationHandlerRegistry {
    private final List<ConversationHandler> handlers;

    public ConversationHandlerRegistry(List<ConversationHandler> handlers) {
        var names = new HashSet<String>();
        for (var handler : handlers) {
            if (handler.intent() == null
                    || handler.intent().isBlank()
                    || !names.add(handler.intent()))
                throw new IllegalArgumentException("Each intent must have exactly one handler");
        }
        this.handlers = List.copyOf(handlers);
    }

    public Optional<ConversationHandler> find(String intent) {
        return handlers.stream()
                .filter(handler -> Objects.equals(handler.intent(), intent))
                .findFirst();
    }

    public List<String> enabledIntents() {
        return Stream.concat(
                        handlers.stream().map(ConversationHandler::intent),
                        Stream.of(AiContract.INTENT_UNKNOWN))
                .distinct()
                .toList();
    }
}
