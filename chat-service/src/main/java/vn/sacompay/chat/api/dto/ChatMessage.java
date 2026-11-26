package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.*;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import vn.sacompay.chat.support.MessageRole;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ChatMessage(
        String messageId,
        long sequence,
        MessageRole role,
        String createdAt,
        String clientMsgId,
        String text,
        Attachment attachment,
        @JsonInclude(JsonInclude.Include.ALWAYS) DraftView draft) {
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Attachment(String mediaType) {}
}
