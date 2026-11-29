package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record OpenChatResponse(
        @JsonProperty("chat_id") String chatId, List<ChatMessage> messages, Config config) {
    public record Config(
            @JsonProperty("image_enabled") boolean imageEnabled,
            @JsonProperty("image_limit_bytes") int imageLimitBytes,
            @JsonProperty("text_limit") int textLimit) {}
}
