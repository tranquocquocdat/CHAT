package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.*;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;

import vn.sacompay.chat.support.MessageRole;

import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonSerialize(using = ChatMessageSerializer.class)
public record ChatMessage(
        String messageId,
        long sequence,
        MessageRole role,
        String createdAt,
        String clientMsgId,
        String text,
        Attachment attachment,
        List<ChatBlock> blocks,
        ActiveDraft activeDraft) {
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Attachment(String mediaType) {}
}
