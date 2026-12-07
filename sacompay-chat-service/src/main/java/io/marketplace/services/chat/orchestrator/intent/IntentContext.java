package io.marketplace.services.chat.orchestrator.intent;

import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.feature.shared.TaskDraft;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.orchestrator.ConversationDecision;

import lombok.Builder;

/** Per-call context only; session, draft and replay remain owned by the database. */
@Builder(toBuilder = true)
public record IntentContext(
        String customerId,
        MessageRequest message,
        TaskDraft previousDraft,
        UnderstandResponse analysis,
        ConversationDecision decision) {}
