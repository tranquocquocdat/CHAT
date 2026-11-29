package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.*;

import vn.sacompay.chat.support.MessageRole;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ChatMessage(
        @JsonProperty("message_id") String messageId,
        long sequence,
        MessageRole role,
        @JsonProperty("created_at") String createdAt,
        @JsonProperty("client_msg_id") String clientMsgId,
        String text,
        Attachment attachment,
        @JsonInclude(JsonInclude.Include.ALWAYS) DraftView draft) {
    public record Attachment(@JsonProperty("media_type") String mediaType) {}
}
