package io.marketplace.services.chat.orchestrator.intent;

import io.marketplace.services.chat.client.ai.response.UnderstandResponse;
import io.marketplace.services.chat.feature.shared.TaskDraft;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.orchestrator.ConversationDecision;

import lombok.Builder;

@Builder(toBuilder = true)
public record IntentContext(
        String customerId,
        MessageRequest message,
        TaskDraft previousDraft,
        UnderstandResponse analysis,
        ConversationDecision decision) {}
