package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record OpenChatResponse(
        String chatId, List<ChatMessage> messages, Config config) {
    public record Config(
            boolean imageEnabled,
            int imageLimitBytes,
            int textLimit) {}
}
