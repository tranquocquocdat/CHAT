package vn.sacompay.chat.persistence;

import vn.sacompay.chat.message.ChatCopy;
import vn.sacompay.chat.support.ApiException;
import vn.sacompay.chat.support.Json;
import vn.sacompay.chat.transfer.DraftActions;
import vn.sacompay.chat.transfer.TransferProcessor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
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

    final JdbcTemplate jdbc;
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
            JdbcTemplate jdbc,
            Json json,
            PlatformTransactionManager manager,
            @Value("${chat.turn-timeout-ms}") long timeout) {
        this.jdbc = jdbc;
        this.json = json;
        this.tx = new TransactionTemplate(manager);
        this.timeout = timeout;
    }

    private Chat owned(String id, String owner, boolean lock) {
        List<Chat> rows =
                jdbc.query(
                        "SELECT chat_id,owner_id,state,next_seq,draft_version,draft_json,image_failures FROM chat_session WHERE chat_id=?"
                                + (lock ? " FOR UPDATE" : ""),
                        (r, n) ->
                                new Chat(
                                        r.getString(1),
                                        r.getString(2),
                                        r.getString(3),
                                        r.getLong(4),
                                        r.getInt(5),
                                        r.getString(6),
                                        r.getInt(7)),
                        id);
        if (rows.isEmpty()
                || !rows.getFirst().owner.equals(owner)
                || !rows.getFirst().state.equals("ACTIVE")) throw ApiException.missing();
        return rows.getFirst();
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
                    jdbc.update(
                            "INSERT INTO chat_session(chat_id,owner_id,state,next_seq,draft_version) VALUES(?,?,'ACTIVE',2,0)",
                            chat,
                            owner);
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
                    jdbc.update("UPDATE chat_session SET state='CLOSED' WHERE chat_id=?", chat);
                });
    }

    public Map<String, Object> replay(String chat, String owner, String client, String hash) {
        owned(chat, owner, false);
        List<Map<String, Object>> rows =
                jdbc.query(
                        "SELECT payload_hash,state,replay_json FROM chat_turn WHERE chat_id=? AND client_message_id=?",
                        (r, n) -> {
                            if (!hash.equals(r.getString(1)))
                                throw new ApiException(
                                        409,
                                        "IDEMPOTENCY_CONFLICT",
                                        "Mã tin nhắn đã được dùng với nội dung khác.",
                                        false);
                            return r.getString(2).equals("COMPLETE")
                                    ? json.read(r.getString(3))
                                    : new LinkedHashMap<String, Object>();
                        },
                        chat,
                        client);
        return rows.isEmpty() || rows.getFirst().isEmpty() ? null : rows.getFirst();
    }

    public Started start(String chat, String owner, Map<String, Object> payload, String hash) {
        return tx.execute(
                status -> {
                    Chat row = owned(chat, owner, true);
                    String client = Json.str(payload.get("client_msg_id"));
                    long now = System.currentTimeMillis();
                    List<Map<String, Object>> existing =
                            jdbc.query(
                                    "SELECT turn_id,payload_hash,state,deadline,user_message_id,replay_json,base_version FROM chat_turn WHERE chat_id=? AND client_message_id=?",
                                    (r, n) -> {
                                        Map<String, Object> m = new HashMap<>();
                                        m.put("turn", r.getString(1));
                                        m.put("hash", r.getString(2));
                                        m.put("state", r.getString(3));
                                        m.put("deadline", r.getLong(4));
                                        m.put("user", r.getString(5));
                                        m.put("replay", r.getString(6));
                                        m.put("base", r.getInt(7));
                                        return m;
                                    },
                                    chat,
                                    client);
                    Map<String, Object> draft = row.draft == null ? null : json.read(row.draft);
                    String attempt = Json.id();
                    if (!existing.isEmpty()) {
                        Map<String, Object> old = existing.getFirst();
                        if (!hash.equals(old.get("hash")))
                            throw new ApiException(
                                    409,
                                    "IDEMPOTENCY_CONFLICT",
                                    "Mã tin nhắn đã được dùng với nội dung khác.",
                                    false);
                        if (old.get("state").equals("COMPLETE"))
                            return new Started(
                                    null,
                                    null,
                                    row.version,
                                    null,
                                    draft,
                                    json.read((String) old.get("replay")));
                        if (((Number) old.get("deadline")).longValue() >= now)
                            throw ApiException.pending();
                        if (((Number) old.get("base")).intValue() != row.version)
                            throw new ApiException(
                                    409,
                                    "TURN_OBSOLETE",
                                    "Phiếu đã thay đổi; không thể nhận lại lượt cũ.",
                                    false);
                        int count =
                                jdbc.update(
                                        "UPDATE chat_turn SET attempt_token=?,deadline=? WHERE turn_id=? AND state='PROCESSING' AND deadline<?",
                                        attempt,
                                        now + timeout,
                                        old.get("turn"),
                                        now);
                        if (count != 1) throw ApiException.pending();
                        Map<String, Object> user =
                                jdbc.queryForObject(
                                        "SELECT body_json FROM chat_message WHERE message_id=?",
                                        (r, n) -> json.read(r.getString(1)),
                                        old.get("user"));
                        return new Started(
                                (String) old.get("turn"), attempt, row.version, user, draft, null);
                    }
                    if (jdbc.queryForObject(
                                    "SELECT COUNT(*) FROM chat_turn WHERE chat_id=? AND state='PROCESSING'",
                                    Integer.class,
                                    chat)
                            > 0) throw ApiException.pending();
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
                    jdbc.update(
                            "UPDATE chat_session SET next_seq=? WHERE chat_id=?",
                            row.next + 1,
                            chat);
                    String turn = Json.id();
                    jdbc.update(
                            "INSERT INTO chat_turn(turn_id,chat_id,client_message_id,payload_hash,state,attempt_token,deadline,base_version,user_message_id) VALUES(?,?,?,?,'PROCESSING',?,?,?,?)",
                            turn,
                            chat,
                            client,
                            hash,
                            attempt,
                            now + timeout,
                            row.version,
                            user.get("message_id"));
                    return new Started(turn, attempt, row.version, user, draft, null);
                });
    }

    public Map<String, Object> finish(
            String chat, String owner, Started start, TransferProcessor.Result processed) {
        return tx.execute(
                status -> {
                    Chat row = owned(chat, owner, true);
                    Integer match =
                            jdbc.queryForObject(
                                    "SELECT COUNT(*) FROM chat_turn WHERE turn_id=? AND attempt_token=? AND state='PROCESSING' AND deadline>=? AND base_version=?",
                                    Integer.class,
                                    start.turn,
                                    start.attempt,
                                    System.currentTimeMillis(),
                                    row.version);
                    if (match == null || match != 1 || row.version != start.baseVersion)
                        throw ApiException.pending();
                    Map<String, Object> draft = processed.draft();
                    int imageFailures =
                            start.user.get("attachment") != null
                                    ? (processed.imageFailure() ? row.imageFailures + 1 : 0)
                                    : row.imageFailures;
                    jdbc.update(
                            "UPDATE chat_session SET image_failures=? WHERE chat_id=?",
                            imageFailures,
                            chat);
                    List<Map<String, Object>> blocks = new ArrayList<>(processed.blocks());
                    if (imageFailures >= maxImageFailures && row.imageFailures < maxImageFailures)
                        blocks.add(ChatCopy.notice("DEMO-IMAGE-DISABLED", "warning"));
                    if (processed.closeDraft() && row.draft != null) {
                        Map<String, Object> closed = json.read(row.draft);
                        int version = row.version + 1;
                        closed.put("version", version);
                        closed.put("status", "CANCELLED");
                        jdbc.update(
                                "INSERT INTO transfer_draft_version(draft_id,version,chat_id,body_json) VALUES(?,?,?,?)",
                                closed.get("draft_id"),
                                version,
                                chat,
                                json.write(closed));
                        jdbc.update(
                                "UPDATE chat_session SET draft_version=?,draft_json=NULL WHERE chat_id=? AND draft_version=?",
                                version,
                                chat,
                                row.version);
                    }
                    if (draft != null
                            && !Objects.equals(
                                    row.draft == null ? null : json.read(row.draft), draft)) {
                        int version = start.baseVersion + 1;
                        draft.put("version", version);
                        jdbc.update(
                                "INSERT INTO transfer_draft_version(draft_id,version,chat_id,body_json) VALUES(?,?,?,?)",
                                draft.get("draft_id"),
                                version,
                                chat,
                                json.write(draft));
                        jdbc.update(
                                "UPDATE chat_session SET draft_version=?,draft_json=? WHERE chat_id=? AND draft_version=?",
                                version,
                                json.write(draft),
                                chat,
                                start.baseVersion);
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
                    jdbc.update(
                            "UPDATE chat_message SET body_json=? WHERE message_id=?",
                            json.write(assistant),
                            assistant.get("message_id"));
                    jdbc.update(
                            "UPDATE chat_session SET next_seq=? WHERE chat_id=?",
                            row.next + 1,
                            chat);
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
                    int count =
                            jdbc.update(
                                    "UPDATE chat_turn SET state='COMPLETE',replay_json=? WHERE turn_id=? AND attempt_token=? AND state='PROCESSING'",
                                    json.write(result),
                                    start.turn,
                                    start.attempt);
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
        jdbc.update(
                "INSERT INTO chat_message(message_id,chat_id,seq,created_at,body_json) VALUES(?,?,?,?,?)",
                m.get("message_id"),
                chat,
                seq,
                System.currentTimeMillis(),
                json.write(m));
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
                if (jdbc.queryForObject(
                                "SELECT COUNT(*) FROM chat_message WHERE chat_id=? AND seq=?",
                                Integer.class,
                                chat,
                                before)
                        != 1) throw new IllegalArgumentException();
            } catch (IllegalArgumentException e) {
                throw new ApiException(
                        400,
                        "INVALID_CURSOR",
                        "Cursor sai định dạng hoặc thuộc phiên khác.",
                        false);
            }
        }
        List<Map<String, Object>> items =
                jdbc.query(
                        "SELECT body_json FROM chat_message WHERE chat_id=? AND seq<? ORDER BY seq DESC FETCH FIRST "
                                + (limit + 1)
                                + " ROWS ONLY",
                        (r, n) -> json.read(r.getString(1)),
                        chat,
                        before);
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
