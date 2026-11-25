package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import vn.sacompay.chat.support.ChatPhase;

import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record OpenChatResponse(
        String chatId, ChatPhase phase, List<ChatMessage> messages, Config config) {
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Config(boolean imageEnabled, int imageLimitBytes, int textLimit) {}
}
