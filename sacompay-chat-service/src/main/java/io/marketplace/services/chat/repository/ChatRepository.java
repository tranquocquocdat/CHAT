package io.marketplace.services.chat.repository;

import io.marketplace.services.chat.client.storage.StoredImage;
import io.marketplace.services.chat.client.transaction.response.VerifiedTransactionResult;
import io.marketplace.services.chat.client.transaction.response.component.TransactionDetails;
import io.marketplace.services.chat.common.constant.AiContract;
import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.constant.DraftStatus;
import io.marketplace.services.chat.common.constant.SessionState;
import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.common.constant.TurnState;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.exception.ErrorCode;
import io.marketplace.services.chat.common.exception.LocalizedApiException;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.config.ChatConfiguration;
import io.marketplace.services.chat.entity.ChatMessageEntity;
import io.marketplace.services.chat.entity.ChatSessionEntity;
import io.marketplace.services.chat.entity.ChatTurnEntity;
import io.marketplace.services.chat.entity.MessageKey;
import io.marketplace.services.chat.entity.TaskDraftEntity;
import io.marketplace.services.chat.feature.shared.ProcessedTurn;
import io.marketplace.services.chat.feature.shared.TaskDraft;
import io.marketplace.services.chat.mapper.ChatMapper;
import io.marketplace.services.chat.model.api.Attachment;
import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.model.api.ChatMessage.RoleEnum;
import io.marketplace.services.chat.model.api.Config;
import io.marketplace.services.chat.model.api.DraftChanges;
import io.marketplace.services.chat.model.api.DraftView;
import io.marketplace.services.chat.model.api.HistoryPage;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.model.api.OpenChatResponse;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.model.api.TransactionReceipt;
import io.marketplace.services.chat.model.api.UpdateDraftResultRequest;
import io.marketplace.services.chat.service.validation.DraftActions;
import io.marketplace.services.chat.utils.HistoryCursor;
import io.marketplace.services.chat.utils.Json;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.*;

@Repository
@Slf4j
@RequiredArgsConstructor
public class ChatRepository {
    record Chat(int version, String draftId, TaskDraft draft) {}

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
    private final ChatMapper mapper;
    private final TransactionTemplate tx;
    private final ChatConfiguration config;
    private final MessageService messageService;
    private final DraftActions draftActions;

    private ChatSessionEntity sessionForCustomer(String id, String customerId, boolean lock) {
        var row = resultSessionForCustomer(id, customerId, lock);
        if (!SessionState.isActive(row.getState())) throw ApiException.missing(messageService);
        return row;
    }

    private Chat activeDraft(ChatSessionEntity row) {
        TaskDraftEntity current =
                row.getCurrentDraftId() == null
                        ? null
                        : drafts.findByDraftIdAndChatId(row.getCurrentDraftId(), row.getChatId())
                                .orElseThrow(
                                        () ->
                                                new IllegalStateException(
                                                        "Invalid current draft ownership"));
        TaskDraft draft = current == null ? null : mapper.readDraft(current);
        if (current != null && !current.getTaskType().equals(draft.taskType().code()))
            throw new IllegalStateException("Draft task type does not match stored document");
        return new Chat(current == null ? 0 : current.getVersion(), row.getCurrentDraftId(), draft);
    }

    public OpenChatResponse open(String customerId) {
        return tx.execute(
                status -> {
                    if (!config.isEnabled())
                        throw new ApiException(
                                ErrorCode.SERVICE_UNAVAILABLE,
                                ErrorCode.SAMI_UNAVAILABLE,
                                messageService.getBilingual("service.unavailable"),
                                true);
                    String chat = Json.id();
                    sessions.saveAndFlush(
                            ChatSessionEntity.builder()
                                    .chatId(chat)
                                    .customerId(customerId)
                                    .build());
                    ChatMessage greeting =
                            message(
                                    chat,
                                    RoleEnum.SAMI,
                                    null,
                                    messageService.getMessage("greeting.welcome"),
                                    null,
                                    null);
                    return new OpenChatResponse(
                            chat,
                            List.of(greeting),
                            new Config(
                                    config.isImageEnabled(),
                                    config.imageLimit(),
                                    ChatProtocol.TEXT_LIMIT));
                });
    }

    public void close(String chat, String customerId) {
        tx.executeWithoutResult(
                status -> {
                    sessionForCustomer(chat, customerId, true);
                    turns.failPending(chat);
                    sessions.closeSession(chat);
                });
    }

    public SendResponse replay(String chat, String customerId, String client, String hash) {
        sessionForCustomer(chat, customerId, false);
        ChatTurnEntity old = turns.findByChatIdAndClientMessageId(chat, client).orElse(null);
        if (old == null) return null;
        checkHash(hash, old);
        if (TurnState.FAILED.name().equals(old.getState()))
            throw new LocalizedApiException(
                    ErrorCode.CONFLICT, ErrorCode.TURN_FAILED, "exception.turn_failed");
        return TurnState.COMPLETE.name().equals(old.getState())
                ? mapper.replay(old.getReplayJson())
                : null;
    }

    public Started start(String chat, String customerId, MessageRequest payload, String hash) {
        return tx.execute(
                status -> {
                    Chat row = activeDraft(sessionForCustomer(chat, customerId, true));
                    String client = payload.getClientMessageId(), attempt = Json.id();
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
                                    mapper.replay(old.getReplayJson()));
                        if (TurnState.FAILED.name().equals(old.getState()))
                            throw new LocalizedApiException(
                                    ErrorCode.CONFLICT,
                                    ErrorCode.TURN_FAILED,
                                    "exception.turn_failed");
                        if (old.getDeadline() >= now) throw ApiException.pending(messageService);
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
                                != 1) throw ApiException.pending(messageService);
                        ChatMessage user =
                                mapper.message(
                                        messages.findByMessageIdAndChatId(
                                                        old.getUserMessageId(), chat)
                                                .orElseThrow());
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
                        throw ApiException.pending(messageService);
                    if (messages.existsById(new MessageKey(chat, client)))
                        throw new ApiException(
                                ErrorCode.CONFLICT,
                                ErrorCode.IDEMPOTENCY_CONFLICT,
                                messageService.getMessage("idempotency.conflict"),
                                false);
                    Attachment attachment =
                            payload.getImage() == null
                                    ? null
                                    : new Attachment(payload.getImage().getMediaType().getValue());
                    ChatMessage user =
                            message(
                                    chat,
                                    RoleEnum.USER,
                                    client,
                                    payload.getText(),
                                    attachment,
                                    null);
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
                                    .userMessageId(user.getMessageId())
                                    .build());
                    return new Started(
                            turn, attempt, row.version, row.draftId, user, row.draft, null);
                });
    }

    public SendResponse finish(
            String chat, String customerId, Started start, ProcessedTurn processed) {
        return finish(chat, customerId, start, processed, null);
    }

    public Attachment imageAttachment(String chat, String customerId, String messageId) {
        sessionForCustomer(chat, customerId, false);
        var message =
                mapper.message(
                        messages.findByMessageIdAndChatId(messageId, chat)
                                .orElseThrow(() -> ApiException.missing(messageService)));
        var attachment = message.getAttachment();
        if (attachment == null || attachment.getUrl() == null)
            throw ApiException.missing(messageService);
        return attachment;
    }

    public SendResponse finish(
            String chat,
            String customerId,
            Started start,
            ProcessedTurn processed,
            StoredImage image) {
        return tx.execute(
                status -> {
                    Chat row = activeDraft(sessionForCustomer(chat, customerId, true));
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
                        throw ApiException.pending(messageService);
                    if (image != null && start.user != null) {
                        start.user.getAttachment().setUrl(image.url());
                        if (messages.updateBody(
                                        chat, start.user.getMessageId(), json.write(start.user))
                                != 1) throw ApiException.pending(messageService);
                    }
                    TaskDraft draft =
                            processed.draft() == null && !processed.closeDraft()
                                    ? row.draft
                                    : processed.draft();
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
                                != 1) throw ApiException.pending(messageService);
                        sessions.pointToDraft(chat, null);
                    }
                    if (draft != null && !sameDraft(row.draft, draft)) {
                        String id = draft.draftId();
                        boolean same = Objects.equals(id, row.draftId);
                        if (same && draft.taskType() != row.draft.taskType())
                            throw ApiException.stale(messageService);
                        int version = same ? row.version + 1 : 1;
                        draft = draft.withVersion(version);
                        if (same) {
                            if (drafts.updateDraft(
                                            id, chat, row.version, version, json.write(draft))
                                    != 1) throw ApiException.pending(messageService);
                        } else {
                            drafts.saveAndFlush(mapper.draftEntity(chat, draft));
                            sessions.pointToDraft(chat, id);
                        }
                    }
                    ChatMessage assistant =
                            message(
                                    chat,
                                    RoleEnum.SAMI,
                                    null,
                                    processed.text(),
                                    null,
                                    draft == null ? null : ChatMapper.draft(draft));
                    SendResponse response =
                            new SendResponse(
                                    chat,
                                    start.user == null
                                            ? List.of(assistant)
                                            : List.of(start.user, assistant));
                    if (turns.complete(start.turn, start.attempt, json.write(response)) != 1)
                        throw ApiException.pending(messageService);
                    return response;
                });
    }

    private boolean sameDraft(TaskDraft previous, TaskDraft current) {
        return previous != null && previous.equals(current);
    }

    public Started startEdit(
            String chat,
            String customerId,
            String draft,
            String request,
            int version,
            String hash,
            DraftChanges changes) {
        return tx.execute(
                status -> {
                    Chat row = activeDraft(sessionForCustomer(chat, customerId, true));
                    var old = turns.findByChatIdAndClientMessageId(chat, request).orElse(null);
                    long now = System.currentTimeMillis();
                    String attempt = Json.id();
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
                                    mapper.replay(old.getReplayJson()));
                        if (TurnState.FAILED.name().equals(old.getState()))
                            throw new LocalizedApiException(
                                    ErrorCode.CONFLICT,
                                    ErrorCode.TURN_FAILED,
                                    "exception.turn_failed");
                        if (old.getDeadline() >= now) throw ApiException.pending(messageService);
                        if (!Objects.equals(old.getBaseDraftId(), row.draftId)
                                || old.getBaseVersion() != row.version)
                            throw ApiException.stale(messageService);
                        if (turns.takeOver(
                                        old.getTurnId(),
                                        attempt,
                                        now + config.turnTimeoutMs(),
                                        now,
                                        row.draftId,
                                        row.version)
                                != 1) throw ApiException.pending(messageService);
                    }
                    if (row.draft == null
                            || !Objects.equals(draft, row.draftId)
                            || row.version != version
                            || !editable(row.draft.status()))
                        throw ApiException.stale(messageService);
                    draftActions.validateChanges(changes, row.draft.taskType());
                    if (old == null && turns.existsByChatIdAndState(chat, TurnState.PENDING.name()))
                        throw ApiException.pending(messageService);
                    String id = old == null ? Json.id() : old.getTurnId();
                    if (old == null) {
                        var turn =
                                ChatTurnEntity.builder()
                                        .turnId(id)
                                        .chatId(chat)
                                        .clientMessageId(request)
                                        .payloadHash(hash)
                                        .attemptToken(attempt)
                                        .deadline(now + config.turnTimeoutMs())
                                        .baseDraftId(draft)
                                        .baseVersion(version)
                                        .build();
                        turn.lifecycle(ChatProtocol.OPERATION_EDIT_DRAFT, null);
                        turns.saveAndFlush(turn);
                    }
                    return new Started(id, attempt, version, draft, null, row.draft, null);
                });
    }

    private static boolean editable(String status) {
        return DraftStatus.PENDING_INPUT.name().equals(status)
                || DraftStatus.PENDING_CONFIRM.name().equals(status);
    }

    private ChatSessionEntity resultSessionForCustomer(
            String chat, String customerId, boolean lock) {
        var session =
                (lock ? sessions.findByIdForUpdate(chat) : sessions.findById(chat))
                        .orElseThrow(() -> ApiException.missing(messageService));
        if (!Objects.equals(customerId, session.getCustomerId()))
            throw ApiException.missing(messageService);
        return session;
    }

    public SendResponse resultReplay(String chat, String customerId, String request, String hash) {
        resultSessionForCustomer(chat, customerId, false);
        var old = turns.findByChatIdAndClientMessageId(chat, request).orElse(null);
        if (old == null) return null;
        checkHash(hash, old);
        if (!TurnState.COMPLETE.name().equals(old.getState()))
            throw ApiException.pending(messageService);
        return mapper.replay(old.getReplayJson());
    }

    public SendResponse linkedResult(
            String chat, String draft, int version, String transactionKey) {
        var linked = turns.findByTransactionKey(transactionKey).orElse(null);
        if (linked == null) return null;
        if (!linked.getChatId().equals(chat)
                || !Objects.equals(linked.getBaseDraftId(), draft)
                || linked.getBaseVersion() != version)
            throw new LocalizedApiException(
                    ErrorCode.CONFLICT,
                    ErrorCode.TRANSACTION_ALREADY_LINKED,
                    "transaction.already_linked",
                    false);
        return mapper.replay(linked.getReplayJson());
    }

    public DraftView executedSnapshot(String chat, String customerId, String draft, int version) {
        resultSessionForCustomer(chat, customerId, false);
        drafts.findByDraftIdAndChatId(draft, chat)
                .orElseThrow(() -> ApiException.missing(messageService));

        long time = Long.MAX_VALUE;
        String id = "";
        while (true) {
            var page = messages.before(chat, time, id, PageRequest.of(0, 100));
            for (var message : page) {
                var snapshot = mapper.message(message).getDraft();
                if (snapshot != null
                        && ChatMapper.draftId(snapshot).equals(draft)
                        && ChatMapper.version(snapshot) == version) {
                    if (!DraftStatus.PENDING_CONFIRM.name().equals(ChatMapper.status(snapshot)))
                        throw new LocalizedApiException(
                                ErrorCode.CONFLICT,
                                ErrorCode.TRANSACTION_MISMATCH,
                                "transaction.mismatch",
                                false);
                    return snapshot;
                }
            }
            if (page.size() < 100)
                throw new LocalizedApiException(
                        ErrorCode.CONFLICT,
                        ErrorCode.TRANSACTION_MISMATCH,
                        "transaction.mismatch",
                        false);
            var last = page.getLast();
            time = last.getCreatedAt();
            id = last.getMessageId();
        }
    }

    public SendResponse commitResult(
            String chat,
            String customerId,
            DraftView approved,
            UpdateDraftResultRequest request,
            String hash,
            VerifiedTransactionResult verified) {
        return tx.execute(
                status -> {
                    var session = resultSessionForCustomer(chat, customerId, true);
                    var replay = resultReplay(chat, customerId, request.getRequestId(), hash);
                    if (replay != null) return replay;
                    String draft = ChatMapper.draftId(approved);
                    if (ChatMapper.version(approved) != request.getExecutedVersion()
                            || !DraftStatus.PENDING_CONFIRM
                                    .name()
                                    .equals(ChatMapper.status(approved)))
                        throw new LocalizedApiException(
                                ErrorCode.CONFLICT,
                                ErrorCode.TRANSACTION_MISMATCH,
                                "transaction.mismatch",
                                false);
                    if (verified == null
                            || !Objects.equals(customerId, verified.customerId())
                            || !Objects.equals(request.getTransactionId(), verified.transactionId())
                            || !Objects.equals(
                                    TransactionDetails.from(approved), verified.executed()))
                        throw new LocalizedApiException(
                                ErrorCode.CONFLICT,
                                ErrorCode.TRANSACTION_MISMATCH,
                                "transaction.mismatch",
                                false);
                    if (!Set.of("SUCCEEDED", "FAILED")
                            .contains(Objects.toString(verified.status(), "")))
                        throw new LocalizedApiException(
                                ErrorCode.CONFLICT,
                                ErrorCode.TRANSACTION_NOT_FINAL,
                                "transaction.not_final",
                                true);
                    String key = approved.getTaskType() + ":" + verified.transactionId();
                    var linked = turns.findByTransactionKey(key).orElse(null);
                    if (linked != null) {
                        if (!linked.getChatId().equals(chat)
                                || !Objects.equals(linked.getBaseDraftId(), draft)
                                || linked.getBaseVersion() != request.getExecutedVersion())
                            throw new LocalizedApiException(
                                    ErrorCode.CONFLICT,
                                    ErrorCode.TRANSACTION_ALREADY_LINKED,
                                    "transaction.already_linked",
                                    false);
                        return mapper.replay(linked.getReplayJson());
                    }
                    var entity =
                            drafts.findByDraftIdAndChatId(draft, chat)
                                    .orElseThrow(() -> ApiException.missing(messageService));
                    if (!entity.getTaskType().equals(approved.getTaskType()))
                        throw new LocalizedApiException(
                                ErrorCode.CONFLICT,
                                ErrorCode.TRANSACTION_MISMATCH,
                                "transaction.mismatch",
                                false);
                    var current = mapper.readDraft(entity);
                    if (Set.of("SUCCEEDED", "FAILED").contains(current.status()))
                        throw new LocalizedApiException(
                                ErrorCode.CONFLICT,
                                ErrorCode.TRANSACTION_MISMATCH,
                                "transaction.mismatch",
                                false);
                    if (turns.existsByChatIdAndBaseDraftIdAndState(
                            chat, draft, TurnState.PENDING.name()))
                        throw ApiException.pending(messageService);
                    TaskDraft terminal =
                            ChatMapper.fromSnapshot(approved)
                                    .withStatus(verified.status())
                                    .withVersion(entity.getVersion() + 1);
                    if (drafts.updateDraft(
                                    draft,
                                    chat,
                                    entity.getVersion(),
                                    terminal.version(),
                                    json.write(terminal))
                            != 1) throw ApiException.pending(messageService);
                    DraftView active = null;
                    if (Objects.equals(session.getCurrentDraftId(), draft))
                        sessions.pointToDraft(chat, null);
                    else if (SessionState.isActive(session.getState())
                            && session.getCurrentDraftId() != null)
                        active =
                                ChatMapper.draft(
                                        mapper.readDraft(
                                                drafts.findByDraftIdAndChatId(
                                                                session.getCurrentDraftId(), chat)
                                                        .orElseThrow()));
                    var assistant =
                            message(
                                    chat,
                                    TaskType.TOPUP.code().equals(approved.getTaskType())
                                            ? RoleEnum.TOPUP_SYSTEM
                                            : RoleEnum.TRANSFER_SYSTEM,
                                    null,
                                    verified.status().equals("SUCCEEDED")
                                            ? messageService.getMessage(
                                                    TaskType.TOPUP
                                                                    .code()
                                                                    .equals(approved.getTaskType())
                                                            ? "topup.succeeded"
                                                            : "transaction.succeeded")
                                            : messageService.getMessage(
                                                    TaskType.TOPUP
                                                                    .code()
                                                                    .equals(approved.getTaskType())
                                                            ? "topup.failed"
                                                            : "transaction.failed"),
                                    null,
                                    active,
                                    ChatMapper.transaction(approved, verified));
                    var response = new SendResponse(chat, List.of(assistant));
                    var turn =
                            ChatTurnEntity.builder()
                                    .turnId(Json.id())
                                    .chatId(chat)
                                    .clientMessageId(request.getRequestId())
                                    .payloadHash(hash)
                                    .attemptToken(Json.id())
                                    .deadline(System.currentTimeMillis())
                                    .baseDraftId(draft)
                                    .baseVersion(request.getExecutedVersion())
                                    .build();
                    turn.lifecycle(ChatProtocol.OPERATION_UPDATE_RESULT, key);
                    turns.saveAndFlush(turn);
                    if (turns.complete(
                                    turn.getTurnId(), turn.getAttemptToken(), json.write(response))
                            != 1) throw ApiException.pending(messageService);
                    return response;
                });
    }

    private ChatMessage message(
            String chat,
            RoleEnum role,
            String client,
            String text,
            Attachment attachment,
            DraftView draft) {
        return message(chat, role, client, text, attachment, draft, null);
    }

    private ChatMessage message(
            String chat,
            RoleEnum role,
            String client,
            String text,
            Attachment attachment,
            DraftView draft,
            TransactionReceipt receipt) {
        Long latest = messages.latestTimestamp(chat);
        long now =
                latest == null
                        ? System.currentTimeMillis()
                        : Math.max(System.currentTimeMillis(), Math.addExact(latest, 1));
        ChatMessage value =
                ChatMapper.message(
                        role == RoleEnum.USER ? client : Json.id(),
                        role,
                        Instant.ofEpochMilli(now).toString(),
                        text,
                        attachment,
                        draft,
                        receipt);
        messages.saveAndFlush(mapper.messageEntity(chat, value));
        return value;
    }

    public List<ChatMessage> aiHistory(String chat, String customerId, ChatMessage current) {
        sessionForCustomer(chat, customerId, false);
        var rows =
                messages.before(
                        chat,
                        Instant.parse(current.getCreatedAt()).toEpochMilli(),
                        current.getMessageId(),
                        PageRequest.of(0, AiContract.HISTORY_SCAN_LIMIT));
        List<ChatMessage> history = new ArrayList<>();
        int userTurns = 0;
        for (var row : rows) {
            var message = mapper.message(row);
            if (message.getTransaction() != null
                    || (message.getRole() != RoleEnum.USER && message.getRole() != RoleEnum.SAMI))
                continue;
            history.add(message);
            if (message.getRole() == RoleEnum.USER && ++userTurns == AiContract.HISTORY_USER_TURNS)
                break;
        }

        while (!history.isEmpty() && history.getLast().getRole() != RoleEnum.USER)
            history.removeLast();
        Collections.reverse(history);
        return List.copyOf(history);
    }

    public HistoryPage history(String chat, String customerId, int limit, String cursor) {
        sessionForCustomer(chat, customerId, false);
        if (limit < 1 || limit > 100)
            throw ApiException.bad(messageService.getMessage("history.limit_range"));
        long before = Long.MAX_VALUE;
        String beforeId = "";
        if (cursor != null) {
            try {
                var position = HistoryCursor.decode(cursor, chat);
                before = position.createdAt();
                beforeId = position.messageId();
                if (!messages.existsByMessageIdAndChatIdAndCreatedAt(beforeId, chat, before))
                    throw new IllegalArgumentException();
            } catch (IllegalArgumentException e) {
                throw new ApiException(
                        ErrorCode.BAD_REQUEST,
                        ErrorCode.INVALID_CURSOR,
                        messageService.getMessage("history.invalid_cursor"),
                        false);
            }
        }
        List<ChatMessageEntity> rows =
                new ArrayList<>(
                        messages.before(chat, before, beforeId, PageRequest.of(0, limit + 1)));
        boolean more = rows.size() > limit;
        if (more) rows.removeLast();
        Collections.reverse(rows);
        List<ChatMessage> items = rows.stream().map(mapper::message).toList();
        String next =
                more
                        ? HistoryCursor.encode(
                                chat,
                                rows.getFirst().getCreatedAt(),
                                rows.getFirst().getMessageId())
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
}
