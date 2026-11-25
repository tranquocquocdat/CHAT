package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import vn.sacompay.chat.support.ChatPhase;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record SendResponse(
        String chatId,
        String turnId,
        ChatPhase phase,
        ChatMessage userMessage,
        ChatMessage assistantMessage,
        boolean imageEnabled) {}
