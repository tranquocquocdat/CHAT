package io.marketplace.services.chat.common.request;

import io.marketplace.services.chat.model.api.MessageRequest;

import tools.jackson.databind.annotation.JsonDeserialize;

@JsonDeserialize(using = InboundMessageDeserializer.class)
public record InboundMessage(MessageRequest message, String payloadHash) {}
