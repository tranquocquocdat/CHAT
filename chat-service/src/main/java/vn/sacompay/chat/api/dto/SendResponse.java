package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record SendResponse(@JsonProperty("chat_id") String chatId, List<ChatMessage> messages) {}
