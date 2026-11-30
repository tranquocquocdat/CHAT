package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record SendResponse(String chatId, List<ChatMessage> messages) {}
