package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.*;

import vn.sacompay.chat.support.ChatProtocol;
import vn.sacompay.chat.support.MessageRole;

import java.io.IOException;

/** Optional user fields are absent; every Sami snapshot explicitly identifies its active draft. */
public final class ChatMessageSerializer extends JsonSerializer<ChatMessage> {
    @Override
    public void serialize(ChatMessage value, JsonGenerator output, SerializerProvider provider)
            throws IOException {
        output.writeStartObject();
        if (value.messageId() != null) output.writeStringField("message_id", value.messageId());
        output.writeNumberField("sequence", value.sequence());
        if (value.role() != null) output.writeStringField("role", value.role().name());
        if (value.createdAt() != null) output.writeStringField("created_at", value.createdAt());
        if (value.clientMsgId() != null)
            output.writeStringField("client_msg_id", value.clientMsgId());
        if (value.text() != null) output.writeStringField(ChatProtocol.TEXT_PROPERTY, value.text());
        if (value.attachment() != null) output.writeObjectField("attachment", value.attachment());
        if (value.blocks() != null) output.writeObjectField("blocks", value.blocks());
        if (value.role() == MessageRole.SAMI || value.activeDraft() != null)
            output.writeObjectField("active_draft", value.activeDraft());
        output.writeEndObject();
    }
}
