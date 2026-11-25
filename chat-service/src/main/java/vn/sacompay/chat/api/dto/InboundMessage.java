package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;

@JsonDeserialize(using = InboundMessageDeserializer.class)
public record InboundMessage(MessageRequest message, String payloadHash) {}
