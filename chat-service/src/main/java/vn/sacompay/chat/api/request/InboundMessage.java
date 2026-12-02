package vn.sacompay.chat.api.request;

import tools.jackson.databind.annotation.JsonDeserialize;
import vn.sacompay.chat.generated.model.MessageRequest;

@JsonDeserialize(using = InboundMessageDeserializer.class)
public record InboundMessage(MessageRequest message, String payloadHash) {}
