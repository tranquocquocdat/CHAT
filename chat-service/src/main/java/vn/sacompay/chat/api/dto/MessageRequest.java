package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import vn.sacompay.chat.support.MessageType;

public record MessageRequest(
        String clientMessageId,
        MessageType type,
        String text,
        String language,
        ImageInput image,
        ActionInput action) {}
