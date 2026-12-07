package io.marketplace.services.chat.orchestrator;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.client.ai.mapper.UnderstandRequestMapper;
import io.marketplace.services.chat.feature.shared.ProcessedTurn;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.orchestrator.handler.ConversationHandler;
import io.marketplace.services.chat.orchestrator.intent.IntentContext;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

class ConversationHandlerRegistryTest {
    private ConversationHandler handler(String intent) {
        return new ConversationHandler() {
            public String intent() {
                return intent;
            }

            public ProcessedTurn handle(IntentContext context) {
                return ProcessedTurn.builder()
                        .draft(context.previousDraft())
                        .text("answer")
                        .build();
            }
        };
    }

    @Test
    void registrationDeterminesRoutingAndIntentsSentToAi() {
        var qa = handler("faq.answer");
        var registry = new ConversationHandlerRegistry(List.of(handler("transfer.domestic"), qa));
        assertThat(registry.find("faq.answer")).containsSame(qa);
        assertThat(registry.find("unregistered")).isEmpty();
        assertThat(registry.find(null)).isEmpty();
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
    void repeatedLookupsDoNotScanHandlerMetadataAfterStartup() {
        var metadataReads = new AtomicInteger();
        var handlers = new ArrayList<ConversationHandler>();
        for (int i = 0; i < 500; i++) {
            String intent = "feature." + i;
            handlers.add(
                    new ConversationHandler() {
                        public String intent() {
                            metadataReads.incrementAndGet();
                            return intent;
                        }

                        public ProcessedTurn handle(IntentContext context) {
                            return ProcessedTurn.builder()
                                    .draft(context.previousDraft())
                                    .text("answer")
                                    .build();
                        }
                    });
        }
        var registry = new ConversationHandlerRegistry(handlers);
        metadataReads.set(0);
        for (int i = 0; i < 5; i++) {
            assertThat(registry.find("feature.499")).containsSame(handlers.getLast());
            assertThat(registry.find("unregistered")).isEmpty();
            assertThat(registry.enabledIntents()).hasSize(501).endsWith("unknown");
        }
        assertThat(metadataReads.get()).as("handler metadata reads after startup").isZero();
    }

    @Test
    void registeredUnknownPreservesOrderAndIsAdvertisedOnce() {
        var unknown = handler("unknown");
        var registry =
                new ConversationHandlerRegistry(
                        List.of(handler("mobile.topup"), unknown, handler("transfer.domestic")));
        assertThat(registry.find("unknown")).containsSame(unknown);
        assertThat(registry.find(null)).isEmpty();
        assertThat(registry.enabledIntents())
                .containsExactly("mobile.topup", "unknown", "transfer.domestic");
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
