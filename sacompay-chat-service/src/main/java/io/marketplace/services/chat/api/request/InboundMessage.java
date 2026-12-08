package io.marketplace.services.chat.api.request;

import io.marketplace.services.chat.model.api.MessageRequest;

public record InboundMessage(MessageRequest message, String payloadHash) {}
