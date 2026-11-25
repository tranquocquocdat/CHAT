package vn.sacompay.chat.persistence;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import vn.sacompay.chat.ai.AiContract;
import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.model.TaskDraft;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.support.ChatProtocol;
import vn.sacompay.chat.support.NoticeCode;
import vn.sacompay.chat.topup.MobileTopupDraft;
import vn.sacompay.chat.transfer.TransferDraft;

import java.time.Instant;
import java.util.Iterator;

/** Tolerant, read-only normalization of historical CLOBs at the persistence boundary. */
@Component
@RequiredArgsConstructor
public class StoredChatJson {
    private final Json json;

    public TaskDraft draft(String stored) {
        if (stored == null) return null;
        JsonNode value = json.node(stored);
        String task =
                value.path("_task_type")
                        .asText(value.path("task_type").asText(AiContract.INTENT_TRANSFER));
        return switch (task) {
            case AiContract.INTENT_TRANSFER -> bind(value, TransferDraft.class);
            case AiContract.INTENT_TOPUP -> bind(value, MobileTopupDraft.class);
            default -> throw new IllegalStateException("Unknown stored draft task type");
        };
    }

    public ChatMessage message(ChatMessageEntity row) {
        JsonNode value = normalize(json.node(row.getBodyJson()));
        if (value instanceof ObjectNode object) {
            if (!object.hasNonNull("message_id")) object.put("message_id", row.getMessageId());
            if (!object.hasNonNull("sequence")) object.put("sequence", row.getSeq());
            if (!object.hasNonNull("created_at"))
                object.put("created_at", Instant.ofEpochMilli(row.getCreatedAt()).toString());
            if (!object.hasNonNull("role"))
                object.put("role", object.has("blocks") ? "SAMI" : "USER");
        }
        return bind(value, ChatMessage.class);
    }

    public ChatMessage message(String stored) {
        return bind(normalize(json.node(stored)), ChatMessage.class);
    }

    public SendResponse replay(String stored) {
        JsonNode value = normalize(json.node(stored));
        if (value instanceof ObjectNode object
                && object.get("assistant_message") instanceof ObjectNode assistant) {
            if (!assistant.has("active_draft") && object.has("active_draft"))
                assistant.set("active_draft", object.get("active_draft"));
            object.remove("blocks");
            object.remove("active_draft");
            object.remove("draft_status");
        }
        // Old responses may carry retired outer properties; select the six stable fields
        // explicitly.
        ObjectNode response = json.mapper.createObjectNode();
        for (String field :
                new String[] {
                    "chat_id",
                    "turn_id",
                    "phase",
                    "user_message",
                    "assistant_message",
                    "image_enabled"
                }) if (value.has(field)) response.set(field, value.get(field));
        return bind(response, SendResponse.class);
    }

    private <T> T bind(JsonNode value, Class<T> type) {
        try {
            return json.mapper
                    .readerFor(type)
                    .without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .readValue(value.traverse(json.mapper));
        } catch (Exception e) {
            throw new IllegalStateException("Invalid stored chat JSON", e);
        }
    }

    private static JsonNode normalize(JsonNode value) {
        if (value instanceof ObjectNode object) {
            object.remove("bank_options");
            object.elements().forEachRemaining(StoredChatJson::normalize);
        } else if (value instanceof ArrayNode array) {
            for (Iterator<JsonNode> items = array.elements(); items.hasNext(); ) {
                JsonNode item = items.next();
                if (ChatProtocol.BLOCK_NOTICE.equals(item.path("type").asText())
                        && (NoticeCode.TB_30.equals(item.path("tb_code").asText())
                                || NoticeCode.TB_30.equals(item.path("code").asText())))
                    items.remove();
                else normalize(item);
            }
        }
        return value;
    }
}
