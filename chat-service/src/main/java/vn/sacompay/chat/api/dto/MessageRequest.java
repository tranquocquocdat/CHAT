package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import vn.sacompay.chat.support.MessageType;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record MessageRequest(
        String clientMsgId,
        MessageType type,
        String text,
        String language,
        ImageInput image,
        ActionInput action) {}
