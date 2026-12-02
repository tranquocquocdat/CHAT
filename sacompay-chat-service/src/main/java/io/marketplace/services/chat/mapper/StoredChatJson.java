package io.marketplace.services.chat.mapper;

import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.entity.ChatMessageEntity;
import io.marketplace.services.chat.model.TaskDraft;
import io.marketplace.services.chat.model.api.Attachment;
import io.marketplace.services.chat.model.api.ChatMessage.RoleEnum;
import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.model.api.DraftView;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.model.api.TransactionReceipt;
import io.marketplace.services.chat.model.topup.MobileTopupDraft;
import io.marketplace.services.chat.model.transfer.TransferDraftState;
import io.marketplace.services.chat.repository.ChatMessageJpaRepository;
import io.marketplace.services.chat.repository.TaskDraftJpaRepository;
import io.marketplace.services.chat.utils.Json;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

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
            case "transfer.domestic" -> bind(value, TransferDraftState.class);
            case "mobile.topup" -> bind(value, MobileTopupDraft.class);
            default -> throw new IllegalStateException("Unknown stored draft task type");
        };
    }

    public ChatMessage message(ChatMessageEntity row) {
        ObjectNode value = object(json.node(row.getBodyJson())).deepCopy();
        if (text(value, "messageId") == null) value.put("messageId", row.getMessageId());
        value.put("createdAt", Instant.ofEpochMilli(row.getCreatedAt()).toString());
        return message(value, row.getChatId(), row);
    }

    public ChatMessage message(String stored) {
        return message(json.node(stored), null);
    }

    public SendResponse replay(String stored) {
        ObjectNode value = object(json.node(stored));
        String chat = text(value, "chatId");
        if (chat == null) chat = text(value, "chat_id");
        final String replayChat = chat;
        List<ChatMessage> messages = new ArrayList<>();
        if (value.path("messages").isArray()) {
            value.path("messages").forEach(item -> messages.add(message(item, replayChat)));
        } else {
            if (value.hasNonNull("user_message"))
                messages.add(message(value.get("user_message"), chat));
            if (value.hasNonNull("assistant_message")) {
                ObjectNode assistant = object(value.get("assistant_message")).deepCopy();
                if (!assistant.has("blocks") && value.has("blocks"))
                    assistant.set("blocks", value.get("blocks"));
                if (!assistant.has("active_draft") && value.has("active_draft"))
                    assistant.set("active_draft", value.get("active_draft"));
                if (!assistant.hasNonNull("role")) assistant.put("role", RoleEnum.SAMI.name());
                messages.add(message(assistant, chat));
            }
        }
        return new SendResponse(chat, List.copyOf(messages));
    }

    private ChatMessage message(JsonNode source, String chat) {
        String id = text(source, "messageId");
        ChatMessageEntity position =
                messages != null && chat != null && id != null
                        ? messages.findByMessageIdAndChatId(id, chat).orElse(null)
                        : null;
        return message(source, chat, position);
    }

    private ChatMessage message(JsonNode source, String chat, ChatMessageEntity position) {
        ObjectNode value = object(source);
        String role = text(value, "role");
        RoleEnum parsedRole =
                role == null
                        ? (value.has("blocks") || value.has("draft") || value.has("active_draft")
                                ? RoleEnum.SAMI
                                : RoleEnum.USER)
                        : RoleEnum.valueOf(role);
        String content = value.has("text") ? text(value, "text") : legacyText(value.path("blocks"));
        Attachment attachment =
                value.hasNonNull("attachment")
                        ? bind(publicKeys(value.get("attachment")), Attachment.class)
                        : null;
        return ChatResponses.message(
                parsedRole == RoleEnum.USER && text(value, "clientMessageId") != null
                        ? text(value, "clientMessageId")
                        : text(value, "messageId"),
                parsedRole,
                position == null
                        ? text(value, "createdAt")
                        : Instant.ofEpochMilli(position.getCreatedAt()).toString(),
                content,
                attachment,
                parsedRole != RoleEnum.USER ? messageDraft(value, chat, position) : null,
                value.hasNonNull("transaction") ? transaction(value.get("transaction")) : null);
    }

    private TransactionReceipt transaction(JsonNode value) {
        ObjectNode receipt = publicKeys(value);
        if (!receipt.hasNonNull("simulated")) receipt.put("simulated", false);
        return bind(receipt, TransactionReceipt.class);
    }

    private DraftView messageDraft(ObjectNode message, String chat, ChatMessageEntity position) {
        // An explicit null snapshot/marker is a close event, even when an old slip remains.
        if (message.has("draft")) return publicDraft(message.get("draft"), null);
        JsonNode active = message.get("active_draft");
        if (active != null && active.isNull()) return null;
        DraftView snapshot = embeddedDraft(message, active);
        if (snapshot != null || active == null) return snapshot;
        long time = position == null ? Long.MAX_VALUE : position.getCreatedAt();
        String id = position == null ? "" : position.getMessageId();
        if (position == null && text(message, "createdAt") != null) {
            time = Instant.parse(text(message, "createdAt")).toEpochMilli();
            id = Objects.toString(text(message, "messageId"), "");
        }
        return resolveActiveDraft(chat, time, id, active);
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

    private DraftView resolveActiveDraft(
            String chat, long before, String beforeId, JsonNode active) {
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
            while (before >= 0) {
                var page = messages.before(chat, before, beforeId, PageRequest.of(0, 100));
                if (page.isEmpty()) break;
                for (var row : page) {
                    if (!chat.equals(row.getChatId())) continue;
                    DraftView snapshot =
                            embeddedDraft(object(json.node(row.getBodyJson())), active);
                    if (snapshot != null) return snapshot;
                }
                before = page.getLast().getCreatedAt();
                beforeId = page.getLast().getMessageId();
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
        if (TaskType.TOPUP.code().equals(draft.path("taskType").asText())) {
            if (!draft.hasNonNull("fee")) draft.put("fee", 0);
            if (!draft.hasNonNull("amountOptions")) draft.putArray("amountOptions");
            if (draft.hasNonNull("defaultAmount")) {
                long suggested = draft.path("defaultAmount").asLong();
                boolean available = false;
                for (var amount : draft.path("amountOptions"))
                    if (amount.asLong() == suggested) available = true;
                if (!available) draft.putNull("defaultAmount");
            }
        } else if (!draft.hasNonNull("beneficiaryOptions")) draft.putArray("beneficiaryOptions");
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
                            : field.replaceAll("([A-Z])", "_$1").toLowerCase(Locale.ROOT);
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
        return Pattern.compile("_([a-z])")
                .matcher(key)
                .replaceAll(match -> match.group(1).toUpperCase(Locale.ROOT));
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
