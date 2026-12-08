package io.marketplace.services.chat.orchestrator;

public record ConversationDecision(ConversationAction action, String replyKey) {}
