package vn.sacompay.chat.persistence;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.model.TaskDraft;
import vn.sacompay.chat.support.Json;
import vn.sacompay.chat.support.MessageRole;
import vn.sacompay.chat.support.TaskType;
import vn.sacompay.chat.topup.MobileTopupDraft;
import vn.sacompay.chat.transfer.TransferDraft;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Read-only compatibility for saved drafts, block messages and completed-turn replays. */
@Component
public class StoredChatJson {
    private final Json json;
    private final ChatMessageJpaRepository messages;
    private final TaskDraftJpaRepository drafts;

    @Autowired
    public StoredChatJson(
            Json json, ChatMessageJpaRepository messages, TaskDraftJpaRepository drafts) {
        this.json = json;
        this.messages = messages;
        this.drafts = drafts;
    }

    public StoredChatJson(Json json) {
        this(json, null, null);
    }

    public TaskDraft draft(String stored) {
        if (stored == null) return null;
        JsonNode value = json.node(stored);
        return switch (taskType(value, null)) {
            case "transfer.domestic" -> bind(value, TransferDraft.class);
            case "mobile.topup" -> bind(value, MobileTopupDraft.class);
            default -> throw new IllegalStateException("Unknown stored draft task type");
        };
    }

    public ChatMessage message(ChatMessageEntity row) {
        ObjectNode value = object(json.node(row.getBodyJson())).deepCopy();
        if (text(value, "messageId") == null) value.put("messageId", row.getMessageId());
        if (!value.hasNonNull("sequence")) value.put("sequence", row.getSeq());
        if (text(value, "createdAt") == null)
            value.put("createdAt", Instant.ofEpochMilli(row.getCreatedAt()).toString());
        return message(value, row.getChatId());
    }

    public ChatMessage message(String stored) {
        return message(json.node(stored), null);
    }

    public SendResponse replay(String stored) {
        ObjectNode value = object(json.node(stored));
        String chat = text(value, "chat_id");
        List<ChatMessage> messages = new ArrayList<>();
        if (value.path("messages").isArray()) {
            value.path("messages").forEach(item -> messages.add(message(item, chat)));
        } else {
            if (value.hasNonNull("user_message"))
                messages.add(message(value.get("user_message"), chat));
            if (value.hasNonNull("assistant_message")) {
                ObjectNode assistant = object(value.get("assistant_message")).deepCopy();
                if (!assistant.has("blocks") && value.has("blocks"))
                    assistant.set("blocks", value.get("blocks"));
                if (!assistant.has("active_draft") && value.has("active_draft"))
                    assistant.set("active_draft", value.get("active_draft"));
                if (!assistant.hasNonNull("role")) assistant.put("role", MessageRole.SAMI.name());
                messages.add(message(assistant, chat));
            }
        }
        return new SendResponse(chat, List.copyOf(messages));
    }

    private ChatMessage message(JsonNode source, String chat) {
        ObjectNode value = object(source);
        String role = text(value, "role");
        MessageRole parsedRole =
                role == null
                        ? (value.has("blocks") || value.has("draft") || value.has("active_draft")
                                ? MessageRole.SAMI
                                : MessageRole.USER)
                        : MessageRole.valueOf(role);
        String content = value.has("text") ? text(value, "text") : legacyText(value.path("blocks"));
        ChatMessage.Attachment attachment =
                value.hasNonNull("attachment")
                        ? bind(publicKeys(value.get("attachment")), ChatMessage.Attachment.class)
                        : null;
        return new ChatMessage(
                text(value, "messageId"),
                value.path("sequence").asLong(),
                parsedRole,
                text(value, "createdAt"),
                text(value, "clientMessageId"),
                content,
                attachment,
                parsedRole == MessageRole.SAMI ? messageDraft(value, chat) : null);
    }

    private DraftView messageDraft(ObjectNode message, String chat) {
        // An explicit null snapshot/marker is a close event, even when an old slip remains.
        if (message.has("draft")) return publicDraft(message.get("draft"), null);
        JsonNode active = message.get("active_draft");
        if (active != null && active.isNull()) return null;
        DraftView snapshot = embeddedDraft(message, active);
        if (snapshot != null || active == null) return snapshot;
        return resolveActiveDraft(chat, message.path("sequence").asLong(Long.MAX_VALUE), active);
    }

    private DraftView embeddedDraft(ObjectNode message, JsonNode active) {
        JsonNode compact = message.get("draft");
        if (compact != null && !compact.isNull() && matchesDraft(compact, active))
            return publicDraft(compact, null);
        DraftView snapshot = null;
        for (JsonNode block : message.path("blocks")) {
            String type = block.path("type").asText();
            if (!type.equals("transfer_draft") && !type.equals("topup_draft")) continue;
            JsonNode candidate = block.get("draft");
            if (candidate == null || candidate.isNull()) continue;
            if (!matchesDraft(candidate, active)) continue;
            snapshot = publicDraft(candidate, type.equals("topup_draft") ? "mobile.topup" : null);
        }
        return snapshot;
    }

    private static boolean matchesDraft(JsonNode candidate, JsonNode active) {
        return active == null
                || Objects.equals(text(active, "draft_id"), text(candidate, "draft_id"))
                        && active.path("version").asInt() == candidate.path("version").asInt();
    }

    private DraftView resolveActiveDraft(String chat, long before, JsonNode active) {
        String id = text(active, "draft_id");
        int version = active.path("version").asInt();
        if (chat != null && id != null && version > 0 && drafts != null) {
            var current = drafts.findByDraftIdAndChatId(id, chat).orElse(null);
            if (current != null
                    && current.getVersion() == version
                    && chat.equals(current.getChatId())) {
                JsonNode body = json.node(current.getBodyJson());
                if (matchesDraft(body, active)) return publicDraft(body, current.getTaskType());
            }
        }
        if (chat != null && id != null && version > 0 && messages != null) {
            while (before > 0) {
                var page =
                        messages.findByChatIdAndSeqLessThanOrderBySeqDesc(
                                chat, before, PageRequest.of(0, 100));
                if (page.isEmpty()) break;
                for (var row : page) {
                    if (!chat.equals(row.getChatId())) continue;
                    DraftView snapshot =
                            embeddedDraft(object(json.node(row.getBodyJson())), active);
                    if (snapshot != null) return snapshot;
                }
                before = page.getLast().getSeq();
            }
        }
        // Null means closed in the compact API. Missing historical data must not become a close.
        throw new IllegalStateException("Legacy active draft snapshot is unavailable");
    }

    private DraftView publicDraft(JsonNode value, String taskHint) {
        if (value == null || value.isNull()) return null;
        ObjectNode draft = publicKeys(value);
        draft.put("taskType", taskType(value, taskHint));
        if (!draft.has("missingFields")) draft.putArray("missingFields");
        return bind(draft, DraftView.class);
    }

    private static String legacyText(JsonNode blocks) {
        List<String> contents = new ArrayList<>();
        for (JsonNode block : blocks) {
            String type = block.path("type").asText();
            if (!type.equals("text") && !type.equals("notice")) continue;
            if (type.equals("notice")
                    && (block.path("tb_code").asText().equals("TB-30")
                            || block.path("code").asText().equals("TB-30"))) continue;
            String content = text(block, "content");
            if (content != null && !content.isBlank()) contents.add(content);
        }
        return contents.isEmpty() ? null : String.join("\n", contents);
    }

    private static String taskType(JsonNode value, String taskHint) {
        if (value.hasNonNull("taskType")) return value.get("taskType").asText();
        if (value.hasNonNull("task_type")) return value.get("task_type").asText();
        if (value.hasNonNull("_task_type")) return value.get("_task_type").asText();
        return taskHint == null ? TaskType.TRANSFER.code() : taskHint;
    }

    private static String text(JsonNode value, String field) {
        JsonNode item = value.get(field);
        if (item == null) {
            String alternate =
                    field.contains("_")
                            ? camelKey(field)
                            : field.replaceAll("([A-Z])", "_$1").toLowerCase(java.util.Locale.ROOT);
            if (field.equals("clientMessageId")) alternate = "client_msg_id";
            item = value.get(alternate);
        }
        return item == null || item.isNull() ? null : item.asText();
    }

    /** Normalize saved wire snapshots only; never rewrite rows or domain draft JSON. */
    private static ObjectNode publicKeys(JsonNode value) {
        ObjectNode result = object(value).deepCopy();
        for (var entry : object(value).properties()) {
            String key = entry.getKey();
            String camel = camelKey(key);
            if (!key.equals(camel)) {
                if (!result.has(camel)) result.set(camel, entry.getValue());
                result.remove(key);
            }
        }
        return result;
    }

    private static String camelKey(String key) {
        if (key.equals("client_msg_id")) return "clientMessageId";
        return java.util.regex.Pattern.compile("_([a-z])")
                .matcher(key)
                .replaceAll(match -> match.group(1).toUpperCase(java.util.Locale.ROOT));
    }

    private static ObjectNode object(JsonNode value) {
        if (!(value instanceof ObjectNode object))
            throw new IllegalStateException("Invalid stored chat JSON object");
        return object;
    }

    private <T> T bind(JsonNode value, Class<T> type) {
        try {
            return json.mapper
                    .readerFor(type)
                    .without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .without(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
                    .readValue(value);
        } catch (Exception e) {
            throw new IllegalStateException("Invalid stored chat JSON", e);
        }
    }
}
