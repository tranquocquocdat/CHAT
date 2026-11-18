package vn.sacompay.chat.persistence;

import vn.sacompay.chat.message.ChatCopy;
import vn.sacompay.chat.support.ApiException;
import vn.sacompay.chat.support.Json;
import vn.sacompay.chat.transfer.DraftActions;
import vn.sacompay.chat.transfer.TransferProcessor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;

/** Every mutation locks the session row. No transaction spans remote HTTP work. */
@Repository
public class ChatRepository {
    record Chat(
            String id,
            String owner,
            String state,
            long next,
            int version,
            String draft,
            int imageFailures) {}

    public record Started(
            String turn,
            String attempt,
            int baseVersion,
            Map<String, Object> user,
            Map<String, Object> draft,
            Map<String, Object> replay) {}

    final ChatSessionJpaRepository sessions;
    final ChatMessageJpaRepository messages;
    final ChatTurnJpaRepository turns;
    final DraftVersionJpaRepository versions;
    final Json json;
    final TransactionTemplate tx;
    final long timeout;

    @Value("${chat.enabled:true}")
    boolean enabled = true;

    @Value("${chat.image-enabled:true}")
    boolean imageEnabled = true;

    @Value("${chat.image-limit:2097152}")
    int imageLimit = 2097152;

    @Value("${chat.max-image-failures:3}")
    int maxImageFailures = 3;

    ChatRepository(
            ChatSessionJpaRepository sessions,
            ChatMessageJpaRepository messages,
            ChatTurnJpaRepository turns,
            DraftVersionJpaRepository versions,
            Json json,
            PlatformTransactionManager manager,
            @Value("${chat.turn-timeout-ms}") long timeout) {
        this.sessions = sessions;
        this.messages = messages;
        this.turns = turns;
        this.versions = versions;
        this.json = json;
        this.tx = new TransactionTemplate(manager);
        this.timeout = timeout;
    }

    private Chat owned(String id, String owner, boolean lock) {
        ChatSessionEntity row =
                (lock ? sessions.findByIdForUpdate(id) : sessions.findById(id))
                        .orElseThrow(ApiException::missing);
        if (!Objects.equals(row.getOwnerId(), owner) || !"ACTIVE".equals(row.getState()))
            throw ApiException.missing();
        return new Chat(
                row.getChatId(),
                row.getOwnerId(),
                row.getState(),
                row.getNextSeq(),
                row.getDraftVersion(),
                row.getDraftJson(),
                row.getImageFailures());
    }

    public Map<String, Object> open(String owner) {
        return tx.execute(
                status -> {
                    if (!enabled)
                        throw new ApiException(
                                503,
                                "SAMI_UNAVAILABLE",
                                ChatCopy.local(
                                        "Sami đang tạm ngưng phục vụ.",
                                        "Sami is temporarily unavailable."),
                                true);
                    String chat = Json.id();
                    sessions.saveAndFlush(
                            ChatSessionEntity.builder().chatId(chat).ownerId(owner).build());
                    Map<String, Object> greeting =
                            message(
                                    chat,
                                    1,
                                    "SAMI",
                                    null,
                                    null,
                                    null,
                                    List.of(
                                            Map.of(
                                                    "type",
                                                    "text",
                                                    "content",
                                                    ChatCopy.local(
                                                            "Xin chào! Sami giúp bạn lập phiếu chuyển tiền. Hãy nhập yêu cầu hoặc gửi ảnh VietQR.",
                                                            "Hello! Sami helps you prepare a transfer draft. Enter a request or send a VietQR image."))));
                    return Map.of(
                            "chat_id",
                            chat,
                            "phase",
                            "CHAT",
                            "messages",
                            List.of(greeting),
                            "config",
                            Map.of(
                                    "image_enabled",
                                    imageEnabled,
                                    "image_limit_bytes",
                                    imageLimit,
                                    "text_limit",
                                    500));
                });
    }

    public void close(String chat, String owner) {
        tx.executeWithoutResult(
                status -> {
                    owned(chat, owner, true);
                    sessions.closeSession(chat);
                });
    }

    public Map<String, Object> replay(String chat, String owner, String client, String hash) {
        owned(chat, owner, false);
        var old = turns.findByChatIdAndClientMessageId(chat, client).orElse(null);
        if (old == null) return null;
        if (!hash.equals(old.getPayloadHash()))
            throw new ApiException(
                    409,
                    "IDEMPOTENCY_CONFLICT",
                    "Mã tin nhắn đã được dùng với nội dung khác.",
                    false);
        return "COMPLETE".equals(old.getState()) ? json.read(old.getReplayJson()) : null;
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
                        if (!hash.equals(old.getPayloadHash()))
                            throw new ApiException(
                                    409,
                                    "IDEMPOTENCY_CONFLICT",
                                    "Mã tin nhắn đã được dùng với nội dung khác.",
                                    false);
                        if (old.getState().equals("COMPLETE"))
                            return new Started(
                                    null,
                                    null,
                                    row.version,
                                    null,
                                    draft,
                                    json.read(old.getReplayJson()));
                        if (old.getDeadline() >= now) throw ApiException.pending();
                        if (old.getBaseVersion() != row.version)
                            throw new ApiException(
                                    409,
                                    "TURN_OBSOLETE",
                                    "Phiếu đã thay đổi; không thể nhận lại lượt cũ.",
                                    false);
                        int count = turns.takeOver(old.getTurnId(), attempt, now + timeout, now);
                        if (count != 1) throw ApiException.pending();
                        Map<String, Object> user =
                                json.read(
                                        messages.findById(old.getUserMessageId())
                                                .orElseThrow()
                                                .getBodyJson());
                        return new Started(
                                old.getTurnId(), attempt, row.version, user, draft, null);
                    }
                    if (turns.existsByChatIdAndState(chat, "PROCESSING"))
                        throw ApiException.pending();
                    if (payload.get("image") != null
                            && (!imageEnabled || row.imageFailures >= maxImageFailures))
                        throw new ApiException(
                                409,
                                "IMAGE_DISABLED",
                                ChatCopy.local(
                                        "Sami chưa đọc được ảnh sau nhiều lần thử. Quý khách vui lòng nhập thông tin bằng chữ.",
                                        "Sami could not read the image after several attempts. Please enter the details as text."),
                                false);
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
                                    "USER",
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
                                    .deadline(now + timeout)
                                    .baseVersion(row.version)
                                    .userMessageId((String) user.get("message_id"))
                                    .build());
                    return new Started(turn, attempt, row.version, user, draft, null);
                });
    }

    public Map<String, Object> finish(
            String chat, String owner, Started start, TransferProcessor.Result processed) {
        return tx.execute(
                status -> {
                    Chat row = owned(chat, owner, true);
                    long match =
                            turns.countValidCompletion(
                                    start.turn,
                                    start.attempt,
                                    System.currentTimeMillis(),
                                    row.version);
                    if (match != 1 || row.version != start.baseVersion)
                        throw ApiException.pending();
                    Map<String, Object> draft = processed.draft();
                    int imageFailures =
                            start.user.get("attachment") != null
                                    ? (processed.imageFailure() ? row.imageFailures + 1 : 0)
                                    : row.imageFailures;
                    sessions.updateImageFailures(chat, imageFailures);
                    List<Map<String, Object>> blocks = new ArrayList<>(processed.blocks());
                    if (imageFailures >= maxImageFailures && row.imageFailures < maxImageFailures)
                        blocks.add(ChatCopy.notice("DEMO-IMAGE-DISABLED", "warning"));
                    if (processed.closeDraft() && row.draft != null) {
                        Map<String, Object> closed = json.read(row.draft);
                        int version = row.version + 1;
                        closed.put("version", version);
                        closed.put("status", "CANCELLED");
                        versions.saveAndFlush(
                                DraftVersionEntity.builder()
                                        .draftId((String) closed.get("draft_id"))
                                        .version(version)
                                        .chatId(chat)
                                        .bodyJson(json.write(closed))
                                        .build());
                        if (sessions.updateDraft(chat, version, null, row.version) != 1)
                            throw ApiException.pending();
                    }
                    if (draft != null
                            && !Objects.equals(
                                    row.draft == null ? null : json.read(row.draft), draft)) {
                        int version = start.baseVersion + 1;
                        draft.put("version", version);
                        versions.saveAndFlush(
                                DraftVersionEntity.builder()
                                        .draftId((String) draft.get("draft_id"))
                                        .version(version)
                                        .chatId(chat)
                                        .bodyJson(json.write(draft))
                                        .build());
                        if (sessions.updateDraft(
                                        chat, version, json.write(draft), start.baseVersion)
                                != 1) throw ApiException.pending();
                    }
                    if (draft != null) {
                        for (Map<String, Object> block : processed.blocks()) {
                            if ("transfer_draft".equals(block.get("type")))
                                Json.map(block.get("draft")).put("version", draft.get("version"));
                            if ("option_list".equals(block.get("type")))
                                block.put("version", draft.get("version"));
                            if ("amount_suggestions".equals(block.get("type")))
                                block.put("version", draft.get("version"));
                        }
                    }
                    Map<String, Object> assistant =
                            message(chat, row.next, "SAMI", null, null, null, blocks);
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
                    result.put("draft_status", draft == null ? null : draft.get("status"));
                    result.put("blocks", blocks);
                    result.put("user_message", start.user);
                    result.put("assistant_message", assistant);
                    result.put("active_draft", active);
                    result.put("image_enabled", imageEnabled && imageFailures < maxImageFailures);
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
        if (limit < 1 || limit > 100) throw ApiException.bad("limit phải từ 1 đến 100.");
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
                        400,
                        "INVALID_CURSOR",
                        "Cursor sai định dạng hoặc thuộc phiên khác.",
                        false);
            }
        }
        List<Map<String, Object>> items =
                new ArrayList<>(
                        messages
                                .findByChatIdAndSeqLessThanOrderBySeqDesc(
                                        chat, before, PageRequest.of(0, limit + 1))
                                .stream()
                                .map(m -> json.read(m.getBodyJson()))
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
