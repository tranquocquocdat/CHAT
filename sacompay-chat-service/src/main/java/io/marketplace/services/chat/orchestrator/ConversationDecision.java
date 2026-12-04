package io.marketplace.services.chat.orchestrator;

/** Per-turn decision, never serialized to Mobile or AI. */
public record ConversationDecision(ConversationAction action, String replyKey) {}
