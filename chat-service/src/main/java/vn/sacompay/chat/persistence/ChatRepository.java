package vn.sacompay.chat.persistence;

import lombok.extern.slf4j.Slf4j;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.application.ProcessedTurn;
import vn.sacompay.chat.config.ChatConfiguration;
import vn.sacompay.chat.message.ChatCopy;
import vn.sacompay.chat.model.TaskDraft;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.support.ChatProtocol;
import vn.sacompay.chat.support.ErrorCode;
import vn.sacompay.chat.support.NoticeCode;
import vn.sacompay.chat.support.SessionState;
import vn.sacompay.chat.transfer.DraftActions;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

/** Every mutation locks the session row. No transaction spans remote HTTP work. */
@Repository
@Slf4j
public class ChatRepository {
    record Chat(long next, int version, String draftId, TaskDraft draft, int imageFailures) {}

    public record Started(
            String turn,
            String attempt,
            int baseVersion,
            String baseDraftId,
            ChatMessage user,
            TaskDraft draft,
            SendResponse replay) {}

    private final ChatSessionJpaRepository sessions;
    private final ChatMessageJpaRepository messages;
    private final ChatTurnJpaRepository turns;
    private final TaskDraftJpaRepository drafts;
    private final Json json;
    private final StoredChatJson stored;
    private final TransactionTemplate tx;
    private final ChatConfiguration config;
    private final MessageService messageService;

    ChatRepository(
            ChatSessionJpaRepository sessions,
            ChatMessageJpaRepository messages,
            ChatTurnJpaRepository turns,
            TaskDraftJpaRepository drafts,
            Json json,
            StoredChatJson stored,
            PlatformTransactionManager manager,
            ChatConfiguration config,
            MessageService messageService) {
        this.sessions = sessions;
        this.messages = messages;
        this.turns = turns;
        this.drafts = drafts;
        this.json = json;
        this.stored = stored;
        this.tx = new TransactionTemplate(manager);
        this.config = config;
        this.messageService = messageService;
    }

    private Chat owned(String id, String owner, boolean lock) {
        ChatSessionEntity row =
                (lock ? sessions.findByIdForUpdate(id) : sessions.findById(id))
                        .orElseThrow(ApiException::missing);
        if (!Objects.equals(row.getOwnerId(), owner) || !SessionState.isActive(row.getState()))
            throw ApiException.missing();
        TaskDraftEntity current =
                row.getCurrentDraftId() == null
                        ? null
                        : drafts.findByDraftIdAndChatId(row.getCurrentDraftId(), id)
                                .orElseThrow(
                                        () ->
                                                new IllegalStateException(
                                                        "Invalid current draft ownership"));
        TaskDraft draft = current == null ? null : stored.draft(current.getBodyJson());
        if (current != null && !current.getTaskType().equals(draft.taskType().code()))
            throw new IllegalStateException("Draft task type does not match stored document");
        return new Chat(
                row.getNextSeq(),
                current == null ? 0 : current.getVersion(),
                row.getCurrentDraftId(),
                draft,
                row.getImageFailures());
    }

    public OpenChatResponse open(String owner) {
        return tx.execute(
                status -> {
                    if (!config.isEnabled()) throw unavailable();
                    String chat = Json.id();
                    sessions.saveAndFlush(
                            ChatSessionEntity.builder().chatId(chat).ownerId(owner).build());
                    ChatMessage greeting =
                            message(
                                    chat,
                                    1,
                                    MessageRole.SAMI,
                                    null,
                                    null,
                                    null,
                                    List.of(
                                            new ChatBlock.Text(
                                                    messageService.getBilingual(
                                                            "greeting.welcome"))),
                                    null);
                    return new OpenChatResponse(
                            chat,
                            ChatPhase.CHAT,
                            List.of(greeting),
                            new OpenChatResponse.Config(
                                    config.isImageEnabled(),
                                    config.imageLimit(),
                                    ChatProtocol.TEXT_LIMIT));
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

    public SendResponse replay(String chat, String owner, String client, String hash) {
        owned(chat, owner, false);
        ChatTurnEntity old = turns.findByChatIdAndClientMessageId(chat, client).orElse(null);
        if (old == null) return null;
        checkHash(hash, old);
        if (TurnState.FAILED.name().equals(old.getState())) throw failedTurn();
        return TurnState.COMPLETE.name().equals(old.getState())
                ? stored.replay(old.getReplayJson())
                : null;
    }

    public Started start(String chat, String owner, MessageRequest payload, String hash) {
        return tx.execute(
                status -> {
                    Chat row = owned(chat, owner, true);
                    String client = payload.clientMsgId(), attempt = Json.id();
                    long now = System.currentTimeMillis();
                    ChatTurnEntity old =
                            turns.findByChatIdAndClientMessageId(chat, client).orElse(null);
                    if (old != null) {
                        checkHash(hash, old);
                        if (TurnState.COMPLETE.name().equals(old.getState()))
                            return new Started(
                                    null,
                                    null,
                                    row.version,
                                    row.draftId,
                                    null,
                                    row.draft,
                                    stored.replay(old.getReplayJson()));
                        if (TurnState.FAILED.name().equals(old.getState())) throw failedTurn();
                        if (old.getDeadline() >= now) throw ApiException.pending();
                        if (!Objects.equals(old.getBaseDraftId(), row.draftId)
                                || old.getBaseVersion() != row.version)
                            throw new ApiException(
                                    ErrorCode.CONFLICT,
                                    ErrorCode.TURN_OBSOLETE,
                                    messageService.getMessage("turn.obsolete"),
                                    false);
                        if (turns.takeOver(
                                        old.getTurnId(),
                                        attempt,
                                        now + config.turnTimeoutMs(),
                                        now,
                                        row.draftId,
                                        row.version)
                                != 1) throw ApiException.pending();
                        ChatMessage user =
                                stored.message(
                                        messages.findById(old.getUserMessageId()).orElseThrow());
                        return new Started(
                                old.getTurnId(),
                                attempt,
                                row.version,
                                row.draftId,
                                user,
                                row.draft,
                                null);
                    }
                    if (turns.existsByChatIdAndState(chat, TurnState.PENDING.name()))
                        throw ApiException.pending();
                    if (payload.image() != null
                            && (!config.isImageEnabled()
                                    || row.imageFailures >= config.maxImageFailures()))
                        throw new ApiException(
                                ErrorCode.CONFLICT,
                                ErrorCode.IMAGE_DISABLED,
                                messageService.getBilingual("service.image_after_failures"),
                                false);
                    if (payload.type() == MessageType.ACTION)
                        DraftActions.validateAction(row.draft, payload.action());
                    ChatMessage.Attachment attachment =
                            payload.image() == null
                                    ? null
                                    : new ChatMessage.Attachment(payload.image().mediaType());
                    ChatMessage user =
                            message(
                                    chat,
                                    row.next,
                                    MessageRole.USER,
                                    client,
                                    payload.text(),
                                    attachment,
                                    null,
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
                                    .userMessageId(user.messageId())
                                    .build());
                    return new Started(
                            turn, attempt, row.version, row.draftId, user, row.draft, null);
                });
    }

    public SendResponse finish(String chat, String owner, Started start, ProcessedTurn processed) {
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
                    TaskDraft draft = processed.draft();
                    int imageFailures =
                            start.user.attachment() != null
                                    ? (processed.imageFailure() ? row.imageFailures + 1 : 0)
                                    : row.imageFailures;
                    sessions.updateImageFailures(chat, imageFailures);
                    List<ChatBlock> blocks = new ArrayList<>(processed.blocks());
                    if (imageFailures >= config.maxImageFailures()
                            && row.imageFailures < config.maxImageFailures())
                        blocks.add(
                                ChatCopy.notice(
                                        NoticeCode.DEMO_IMAGE_DISABLED,
                                        ChatProtocol.LEVEL_WARNING));
                    if (processed.closeDraft() && row.draft != null) {
                        TaskDraft closed =
                                row.draft
                                        .withVersion(row.version + 1)
                                        .withStatus(DraftStatus.CLOSED.name());
                        if (drafts.updateDraft(
                                        row.draftId,
                                        chat,
                                        row.version,
                                        row.version + 1,
                                        json.write(closed))
                                != 1) throw ApiException.pending();
                        sessions.pointToDraft(chat, null);
                    }
                    if (draft != null && !sameDraft(row.draft, draft)) {
                        String id = draft.draftId();
                        boolean same = Objects.equals(id, row.draftId);
                        if (same && draft.taskType() != row.draft.taskType())
                            throw ApiException.stale();
                        int version = same ? row.version + 1 : 1;
                        draft = draft.withVersion(version);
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
                                            draft.taskType().code()));
                            sessions.pointToDraft(chat, id);
                        }
                    }
                    if (draft != null) {
                        int version = draft.version();
                        blocks = blocks.stream().map(block -> block.withVersion(version)).toList();
                    }
                    ActiveDraft active =
                            draft == null
                                    ? null
                                    : new ActiveDraft(draft.draftId(), draft.version());
                    ChatMessage assistant =
                            message(
                                    chat,
                                    row.next,
                                    MessageRole.SAMI,
                                    null,
                                    null,
                                    null,
                                    blocks,
                                    active);
                    sessions.updateNextSequence(chat, row.next + 1);
                    SendResponse response =
                            new SendResponse(
                                    chat,
                                    start.turn,
                                    processed.phase(),
                                    start.user,
                                    assistant,
                                    config.isImageEnabled()
                                            && imageFailures < config.maxImageFailures());
                    if (turns.complete(start.turn, start.attempt, json.write(response)) != 1)
                        throw ApiException.pending();
                    return response;
                });
    }

    private boolean sameDraft(TaskDraft previous, TaskDraft current) {
        return previous != null
                && json.mapper.valueToTree(previous).equals(json.mapper.valueToTree(current));
    }

    private ChatMessage message(
            String chat,
            long seq,
            MessageRole role,
            String client,
            String text,
            ChatMessage.Attachment attachment,
            List<ChatBlock> blocks,
            ActiveDraft active) {
        long now = System.currentTimeMillis();
        ChatMessage value =
                new ChatMessage(
                        Json.id(),
                        seq,
                        role,
                        Instant.ofEpochMilli(now).toString(),
                        client,
                        text,
                        attachment,
                        blocks,
                        active);
        messages.saveAndFlush(
                ChatMessageEntity.builder()
                        .messageId(value.messageId())
                        .chatId(chat)
                        .seq(seq)
                        .createdAt(now)
                        .bodyJson(json.write(value))
                        .build());
        return value;
    }

    public HistoryPage history(String chat, String owner, int limit, String cursor) {
        owned(chat, owner, false);
        if (limit < 1 || limit > 100)
            throw ApiException.bad(messageService.getMessage("history.limit_range"));
        long before = Long.MAX_VALUE;
        if (cursor != null) {
            try {
                String decoded =
                        new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
                String[] parts = decoded.split(":", -1);
                if (parts.length != 2 || !parts[0].equals(chat))
                    throw new IllegalArgumentException();
                before = Long.parseLong(parts[1]);
                if (before < 1 || !messages.existsByChatIdAndSeq(chat, before))
                    throw new IllegalArgumentException();
            } catch (IllegalArgumentException e) {
                throw new ApiException(
                        ErrorCode.BAD_REQUEST,
                        ErrorCode.INVALID_CURSOR,
                        messageService.getMessage("history.invalid_cursor"),
                        false);
            }
        }
        List<ChatMessage> items =
                new ArrayList<>(
                        messages
                                .findByChatIdAndSeqLessThanOrderBySeqDesc(
                                        chat, before, PageRequest.of(0, limit + 1))
                                .stream()
                                .map(stored::message)
                                .toList());
        boolean more = items.size() > limit;
        if (more) items.removeLast();
        Collections.reverse(items);
        String next =
                more
                        ? Base64.getUrlEncoder()
                                .withoutPadding()
                                .encodeToString(
                                        (chat + ":" + items.getFirst().sequence())
                                                .getBytes(StandardCharsets.UTF_8))
                        : null;
        return new HistoryPage(items, next, more);
    }

    private void checkHash(String hash, ChatTurnEntity old) {
        if (!hash.equals(old.getPayloadHash()))
            throw new ApiException(
                    ErrorCode.CONFLICT,
                    ErrorCode.IDEMPOTENCY_CONFLICT,
                    messageService.getMessage("idempotency.conflict"),
                    false);
    }

    private ApiException unavailable() {
        return new ApiException(
                ErrorCode.SERVICE_UNAVAILABLE,
                ErrorCode.SAMI_UNAVAILABLE,
                messageService.getBilingual("service.unavailable"),
                true);
    }

    private static ApiException failedTurn() {
        return new ApiException(
                ErrorCode.CONFLICT,
                ErrorCode.TURN_FAILED,
                ChatCopy.local(
                        "Lượt đã kết thúc lỗi. Hãy gửi yêu cầu mới với ID mới.",
                        "This turn failed. Send a new request with a new client ID."),
                false);
    }
}
