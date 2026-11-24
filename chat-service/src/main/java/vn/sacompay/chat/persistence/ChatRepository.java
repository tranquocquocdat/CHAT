package vn.sacompay.chat.persistence;

import lombok.extern.slf4j.Slf4j;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import vn.sacompay.chat.application.ProcessedTurn;
import vn.sacompay.chat.config.ChatConfiguration;
import vn.sacompay.chat.message.BasicChatPayload;
import vn.sacompay.chat.message.ChatCopy;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.transfer.DraftActions;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;

/** Every mutation locks the session row. No transaction spans remote HTTP work. */
@Repository
@Slf4j
public class ChatRepository {
    record Chat(
            String id,
            String owner,
            String state,
            long next,
            int version,
            String draftId,
            String draft,
            int imageFailures) {}

    public record Started(
            String turn,
            String attempt,
            int baseVersion,
            String baseDraftId,
            Map<String, Object> user,
            Map<String, Object> draft,
            Map<String, Object> replay) {}

    private final ChatSessionJpaRepository sessions;
    private final ChatMessageJpaRepository messages;
    private final ChatTurnJpaRepository turns;
    private final TaskDraftJpaRepository drafts;
    private final Json json;
    private final TransactionTemplate tx;
    private final ChatConfiguration config;
    private final MessageService messageService;

    ChatRepository(
            ChatSessionJpaRepository sessions,
            ChatMessageJpaRepository messages,
            ChatTurnJpaRepository turns,
            TaskDraftJpaRepository drafts,
            Json json,
            PlatformTransactionManager manager,
            ChatConfiguration config,
            MessageService messageService) {
        this.sessions = sessions;
        this.messages = messages;
        this.turns = turns;
        this.drafts = drafts;
        this.json = json;
        this.tx = new TransactionTemplate(manager);
        this.config = config;
        this.messageService = messageService;
    }

    private Chat owned(String id, String owner, boolean lock) {
        ChatSessionEntity row =
                (lock ? sessions.findByIdForUpdate(id) : sessions.findById(id))
                        .orElseThrow(ApiException::missing);
        if (!Objects.equals(row.getOwnerId(), owner) || !SessionState.isActive(row.getState())) {
            throw ApiException.missing();
        }
        TaskDraftEntity draft =
                row.getCurrentDraftId() == null
                        ? null
                        : drafts.findByDraftIdAndChatId(row.getCurrentDraftId(), id)
                                .orElseThrow(
                                        () ->
                                                new IllegalStateException(
                                                        "Invalid current draft ownership"));
        if (draft != null
                && !draft.getTaskType()
                        .equals(TaskType.fromDraft(json.read(draft.getBodyJson())).code()))
            throw new IllegalStateException("Draft task type does not match stored document");
        return new Chat(
                row.getChatId(),
                row.getOwnerId(),
                row.getState(),
                row.getNextSeq(),
                draft == null ? 0 : draft.getVersion(),
                row.getCurrentDraftId(),
                draft == null ? null : draft.getBodyJson(),
                row.getImageFailures());
    }

    public Map<String, Object> open(String owner) {
        return tx.execute(
                status -> {
                    if (!config.isEnabled()) {
                        throw new ApiException(
                                ErrorCode.SERVICE_UNAVAILABLE,
                                ErrorCode.SAMI_UNAVAILABLE,
                                messageService.getBilingual("service.unavailable"),
                                true);
                    }
                    String chat = Json.id();
                    sessions.saveAndFlush(
                            ChatSessionEntity.builder().chatId(chat).ownerId(owner).build());
                    Map<String, Object> greeting =
                            message(
                                    chat,
                                    1,
                                    MessageRole.SAMI.name(),
                                    null,
                                    null,
                                    null,
                                    List.of(
                                            Map.of(
                                                    "type",
                                                    "text",
                                                    "content",
                                                    messageService.getBilingual(
                                                            "greeting.welcome"))));
                    return Map.of(
                            "chat_id",
                            chat,
                            "phase",
                            ChatPhase.CHAT.name(),
                            "messages",
                            List.of(greeting),
                            "config",
                            Map.of(
                                    "image_enabled",
                                    config.isImageEnabled(),
                                    "image_limit_bytes",
                                    config.imageLimit(),
                                    "text_limit",
                                    500));
                });
    }

    public void close(String chat, String owner) {
        tx.executeWithoutResult(
                status -> {
                    owned(chat, owner, true);
                    turns.failPending(chat);
                    sessions.closeSession(chat);
                });
    }

    public Map<String, Object> replay(String chat, String owner, String client, String hash) {
        owned(chat, owner, false);
        var old = turns.findByChatIdAndClientMessageId(chat, client).orElse(null);
        if (old == null) return null;
        if (!hash.equals(old.getPayloadHash())) {
            throw new ApiException(
                    ErrorCode.CONFLICT,
                    ErrorCode.IDEMPOTENCY_CONFLICT,
                    messageService.getMessage("idempotency.conflict"),
                    false);
        }
        if (TurnState.FAILED.name().equals(old.getState())) throw failedTurn();
        return TurnState.COMPLETE.name().equals(old.getState())
                ? readResponse(old.getReplayJson())
                : null;
    }

    public Started start(String chat, String owner, Map<String, Object> payload, String hash) {
        return tx.execute(
                status -> {
                    Chat row = owned(chat, owner, true);
                    String client = Json.str(payload.get("client_msg_id"));
                    long now = System.currentTimeMillis();
                    var existing = turns.findByChatIdAndClientMessageId(chat, client);
                    Map<String, Object> draft = row.draft == null ? null : json.read(row.draft);
                    String attempt = Json.id();
                    if (existing.isPresent()) {
                        var old = existing.get();
                        if (!hash.equals(old.getPayloadHash())) {
                            throw new ApiException(
                                    ErrorCode.CONFLICT,
                                    ErrorCode.IDEMPOTENCY_CONFLICT,
                                    messageService.getMessage("idempotency.conflict"),
                                    false);
                        }
                        if (old.getState().equals(TurnState.COMPLETE.name())) {
                            return new Started(
                                    null,
                                    null,
                                    row.version,
                                    row.draftId,
                                    null,
                                    draft,
                                    readResponse(old.getReplayJson()));
                        }
                        if (TurnState.FAILED.name().equals(old.getState())) throw failedTurn();
                        if (old.getDeadline() >= now) throw ApiException.pending();
                        if (!Objects.equals(old.getBaseDraftId(), row.draftId)
                                || old.getBaseVersion() != row.version)
                            throw new ApiException(
                                    409,
                                    "TURN_OBSOLETE",
                                    messageService.getMessage("turn.obsolete"),
                                    false);
                        int count =
                                turns.takeOver(
                                        old.getTurnId(),
                                        attempt,
                                        now + config.turnTimeoutMs(),
                                        now,
                                        row.draftId,
                                        row.version);
                        if (count != 1) throw ApiException.pending();
                        Map<String, Object> user =
                                json.read(
                                        messages.findById(old.getUserMessageId())
                                                .orElseThrow()
                                                .getBodyJson());
                        return new Started(
                                old.getTurnId(),
                                attempt,
                                row.version,
                                row.draftId,
                                user,
                                draft,
                                null);
                    }
                    if (turns.existsByChatIdAndState(chat, TurnState.PENDING.name())) {
                        throw ApiException.pending();
                    }
                    if (payload.get("image") != null
                            && (!config.isImageEnabled()
                                    || row.imageFailures >= config.maxImageFailures())) {
                        throw new ApiException(
                                ErrorCode.CONFLICT,
                                ErrorCode.IMAGE_DISABLED,
                                messageService.getBilingual("service.image_after_failures"),
                                false);
                    }
                    if ("ACTION".equals(payload.get("type")))
                        DraftActions.validateAction(draft, Json.map(payload.get("action")));
                    Map<String, Object> attachment = null;
                    if (payload.get("image") != null)
                        attachment =
                                Map.of(
                                        "media_type",
                                        Json.map(payload.get("image")).get("media_type"));
                    Map<String, Object> user =
                            message(
                                    chat,
                                    row.next,
                                    MessageRole.USER.name(),
                                    client,
                                    Json.str(payload.get("text")),
                                    attachment,
                                    null);
                    sessions.updateNextSequence(chat, row.next + 1);
                    String turn = Json.id();
                    turns.saveAndFlush(
                            ChatTurnEntity.builder()
                                    .turnId(turn)
                                    .chatId(chat)
                                    .clientMessageId(client)
                                    .payloadHash(hash)
                                    .attemptToken(attempt)
                                    .deadline(now + config.turnTimeoutMs())
                                    .baseDraftId(row.draftId)
                                    .baseVersion(row.version)
                                    .userMessageId((String) user.get("message_id"))
                                    .build());
                    return new Started(turn, attempt, row.version, row.draftId, user, draft, null);
                });
    }

    public Map<String, Object> finish(
            String chat, String owner, Started start, ProcessedTurn processed) {
        return tx.execute(
                status -> {
                    Chat row = owned(chat, owner, true);
                    long match =
                            turns.countValidCompletion(
                                    start.turn,
                                    start.attempt,
                                    System.currentTimeMillis(),
                                    row.version,
                                    row.draftId);
                    if (match != 1
                            || row.version != start.baseVersion
                            || !Objects.equals(row.draftId, start.baseDraftId))
                        throw ApiException.pending();
                    Map<String, Object> draft = processed.draft();
                    int imageFailures =
                            start.user.get("attachment") != null
                                    ? (processed.imageFailure() ? row.imageFailures + 1 : 0)
                                    : row.imageFailures;
                    sessions.updateImageFailures(chat, imageFailures);
                    List<Map<String, Object>> blocks = new ArrayList<>(processed.blocks());
                    if (imageFailures >= config.maxImageFailures()
                            && row.imageFailures < config.maxImageFailures()) {
                        blocks.add(ChatCopy.notice("DEMO-IMAGE-DISABLED", "warning"));
                    }
                    if (processed.closeDraft() && row.draft != null) {
                        Map<String, Object> closed = json.read(row.draft);
                        closed.put("version", row.version + 1);
                        closed.put("status", "CLOSED");
                        if (drafts.updateDraft(
                                        row.draftId,
                                        chat,
                                        row.version,
                                        row.version + 1,
                                        json.write(closed))
                                != 1) throw ApiException.pending();
                        sessions.pointToDraft(chat, null);
                    }
                    if (draft != null
                            && !Objects.equals(
                                    row.draft == null ? null : json.read(row.draft), draft)) {
                        String id = (String) draft.get("draft_id");
                        boolean same = Objects.equals(id, row.draftId);
                        if (same
                                && TaskType.fromDraft(draft)
                                        != TaskType.fromDraft(json.read(row.draft)))
                            throw ApiException.stale();
                        int version = same ? row.version + 1 : 1;
                        draft.put("version", version);
                        if (same) {
                            if (drafts.updateDraft(
                                            id, chat, row.version, version, json.write(draft))
                                    != 1) throw ApiException.pending();
                        } else {
                            drafts.saveAndFlush(
                                    new TaskDraftEntity(
                                            id,
                                            chat,
                                            version,
                                            json.write(draft),
                                            TaskType.fromDraft(draft).code()));
                            sessions.pointToDraft(chat, id);
                        }
                    }
                    if (draft != null) {
                        for (Map<String, Object> block : processed.blocks()) {
                            if (Set.of("transfer_draft", "topup_draft").contains(block.get("type")))
                                Json.map(block.get("draft")).put("version", draft.get("version"));
                            if ("option_list".equals(block.get("type")))
                                block.put("version", draft.get("version"));
                            if ("amount_suggestions".equals(block.get("type")))
                                block.put("version", draft.get("version"));
                        }
                    }
                    Map<String, Object> assistant =
                            message(
                                    chat,
                                    row.next,
                                    MessageRole.SAMI.name(),
                                    null,
                                    null,
                                    null,
                                    blocks);
                    Map<String, Object> active =
                            draft == null
                                    ? null
                                    : Map.of(
                                            "draft_id",
                                            draft.get("draft_id"),
                                            "version",
                                            draft.get("version"));
                    assistant.put("active_draft", active);
                    messages.updateBody(
                            (String) assistant.get("message_id"), json.write(assistant));
                    sessions.updateNextSequence(chat, row.next + 1);
                    Map<String, Object> result = new LinkedHashMap<>();
                    result.put("chat_id", chat);
                    result.put("turn_id", start.turn);
                    result.put("phase", processed.phase());
                    result.put("user_message", start.user);
                    result.put("assistant_message", assistant);
                    result.put(
                            "image_enabled",
                            config.isImageEnabled() && imageFailures < config.maxImageFailures());
                    int count = turns.complete(start.turn, start.attempt, json.write(result));
                    if (count != 1) throw ApiException.pending();
                    return result;
                });
    }

    private Map<String, Object> message(
            String chat,
            long seq,
            String role,
            String client,
            String text,
            Map<String, Object> attachment,
            List<Map<String, Object>> blocks) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("message_id", Json.id());
        m.put("sequence", seq);
        m.put("role", role);
        m.put("created_at", Instant.now().toString());
        if (client != null) m.put("client_msg_id", client);
        if (text != null) m.put("text", text);
        if (attachment != null) m.put("attachment", attachment);
        if (blocks != null) m.put("blocks", blocks);
        m = BasicChatPayload.project(m);
        messages.saveAndFlush(
                ChatMessageEntity.builder()
                        .messageId((String) m.get("message_id"))
                        .chatId(chat)
                        .seq(seq)
                        .createdAt(System.currentTimeMillis())
                        .bodyJson(json.write(m))
                        .build());
        return m;
    }

    public Map<String, Object> history(String chat, String owner, int limit, String cursor) {
        owned(chat, owner, false);
        if (limit < 1 || limit > 100) {
            throw ApiException.bad(messageService.getMessage("history.limit_range"));
        }
        long before = Long.MAX_VALUE;
        if (cursor != null) {
            try {
                String decoded =
                        new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
                String[] parts = decoded.split(":", -1);
                if (parts.length != 2 || !parts[0].equals(chat))
                    throw new IllegalArgumentException();
                before = Long.parseLong(parts[1]);
                if (before < 1) throw new IllegalArgumentException();
                if (!messages.existsByChatIdAndSeq(chat, before))
                    throw new IllegalArgumentException();
            } catch (IllegalArgumentException e) {
                throw new ApiException(
                        ErrorCode.BAD_REQUEST,
                        ErrorCode.INVALID_CURSOR,
                        messageService.getMessage("history.invalid_cursor"),
                        false);
            }
        }
        List<Map<String, Object>> items =
                new ArrayList<>(
                        messages
                                .findByChatIdAndSeqLessThanOrderBySeqDesc(
                                        chat, before, PageRequest.of(0, limit + 1))
                                .stream()
                                .map(m -> readResponse(m.getBodyJson()))
                                .toList());
        boolean more = items.size() > limit;
        if (more) items.removeLast();
        Collections.reverse(items);
        String next =
                more
                        ? Base64.getUrlEncoder()
                                .withoutPadding()
                                .encodeToString(
                                        (chat + ":" + items.getFirst().get("sequence"))
                                                .getBytes(StandardCharsets.UTF_8))
                        : null;
        Map<String, Object> page = new LinkedHashMap<>();
        page.put("items", items);
        page.put("next_cursor", next);
        page.put("has_more", more);
        return page;
    }

    /** Project legacy stored responses onto the current contract without rewriting DB. */
    private Map<String, Object> readResponse(String stored) {
        Map<String, Object> response = json.read(stored);
        removeLegacyBankCatalog(response);
        if (response.get("assistant_message") instanceof Map<?, ?>) {
            Map<String, Object> assistant = Json.map(response.get("assistant_message"));
            if (!assistant.containsKey("active_draft") && response.containsKey("active_draft")) {
                assistant.put("active_draft", response.get("active_draft"));
            }
            response.remove("blocks");
            response.remove("active_draft");
            response.remove("draft_status");
        }
        return BasicChatPayload.project(response);
    }

    private static void removeLegacyBankCatalog(Object value) {
        if (value instanceof Map<?, ?> object) {
            object.remove("bank_options");
            object.values().forEach(ChatRepository::removeLegacyBankCatalog);
        } else if (value instanceof List<?> list) {
            list.forEach(ChatRepository::removeLegacyBankCatalog);
        }
    }

    private static ApiException failedTurn() {
        return new ApiException(
                409,
                "TURN_FAILED",
                ChatCopy.local(
                        "Lượt đã kết thúc lỗi. Hãy gửi yêu cầu mới với ID mới.",
                        "This turn failed. Send a new request with a new client ID."),
                false);
    }

    public static String hash(Map<String, Object> payload, Json json) {
        try {
            return HexFormat.of()
                    .formatHex(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(
                                            json.write(canonical(payload))
                                                    .getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static Object canonical(Object value) {
        if (value instanceof Map<?, ?> map) {
            TreeMap<String, Object> sorted = new TreeMap<>();
            map.forEach((k, v) -> sorted.put(k.toString(), canonical(v)));
            return sorted;
        }
        if (value instanceof List<?> list)
            return list.stream().map(ChatRepository::canonical).toList();
        return value;
    }
}
