package io.marketplace.services.chat.orchestrator;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.client.ai.mapper.UnderstandRequestMapper;
import io.marketplace.services.chat.model.ProcessedTurn;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.orchestrator.handler.ConversationHandler;
import io.marketplace.services.chat.orchestrator.intent.IntentContext;

import org.junit.jupiter.api.Test;

import java.util.List;

class ConversationHandlerRegistryTest {
    private ConversationHandler handler(String intent) {
        return new ConversationHandler() {
            public String intent() {
                return intent;
            }

            public ProcessedTurn handle(IntentContext context) {
                return new ProcessedTurn(context.previousDraft(), "answer");
            }
        };
    }

    @Test
    void registrationDeterminesRoutingAndIntentsSentToAi() {
        var qa = handler("faq.answer");
        var registry = new ConversationHandlerRegistry(List.of(handler("transfer.domestic"), qa));
        assertThat(registry.find("faq.answer")).containsSame(qa);
        assertThat(registry.find("unregistered")).isEmpty();
        var request =
                new UnderstandRequestMapper(registry.enabledIntents())
                        .map(
                                "t",
                                new MessageRequest("id", MessageRequest.TypeEnum.TEXT)
                                        .text("question"),
                                null);
        assertThat(request.intentsEnabled())
                .containsExactly("transfer.domestic", "faq.answer", "unknown");
        assertThat(qa.draftType()).isNull();
    }

    @Test
    void rejectsMissingIntentInsteadOfAdvertisingAnInternalActionToAi() {
        assertThatThrownBy(() -> new ConversationHandlerRegistry(List.of(handler(null))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ConversationHandlerRegistry(List.of(handler(" "))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void duplicateHandlersFailInsteadOfSilentlyChoosingOne() {
        assertThatThrownBy(
                        () ->
                                new ConversationHandlerRegistry(
                                        List.of(handler("faq.answer"), handler("faq.answer"))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
