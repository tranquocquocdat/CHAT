package io.marketplace.services.chat.orchestrator.handler;

import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.feature.shared.ProcessedTurn;
import io.marketplace.services.chat.orchestrator.intent.IntentContext;

import org.jspecify.annotations.Nullable;

public interface ConversationHandler {
    String intent();

    ProcessedTurn handle(IntentContext context);

    /** Only draft-producing intents participate in fill/cancel/confirmation rules. */
    default @Nullable TaskType draftType() {
        return null;
    }
}
