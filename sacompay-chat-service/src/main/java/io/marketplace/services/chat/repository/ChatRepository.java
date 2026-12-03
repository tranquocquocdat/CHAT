package io.marketplace.services.chat.repository;

import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.constant.DraftStatus;
import io.marketplace.services.chat.common.constant.ErrorCode;
import io.marketplace.services.chat.common.constant.SessionState;
import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.common.constant.TurnState;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.config.ChatConfiguration;
import io.marketplace.services.chat.entity.ChatMessageEntity;
import io.marketplace.services.chat.entity.ChatSessionEntity;
import io.marketplace.services.chat.entity.ChatTurnEntity;
import io.marketplace.services.chat.entity.MessageKey;
import io.marketplace.services.chat.entity.TaskDraftEntity;
import io.marketplace.services.chat.mapper.ChatResponses;
import io.marketplace.services.chat.mapper.StoredChatJson;
import io.marketplace.services.chat.model.BankInfo;
import io.marketplace.services.chat.model.ProcessedTurn;
import io.marketplace.services.chat.model.TaskDraft;
import io.marketplace.services.chat.model.api.Attachment;
import io.marketplace.services.chat.model.api.ChatMessage.RoleEnum;
import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.model.api.Config;
import io.marketplace.services.chat.model.api.DraftChanges;
import io.marketplace.services.chat.model.api.DraftView;
import io.marketplace.services.chat.model.api.HistoryPage;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.model.api.OpenChatResponse;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.model.api.TopupDraft;
import io.marketplace.services.chat.model.api.TransactionReceipt;
import io.marketplace.services.chat.model.api.TransferDraft;
import io.marketplace.services.chat.model.api.UpdateDraftResultRequest;
import io.marketplace.services.chat.model.topup.MobileTopupDraft;
import io.marketplace.services.chat.model.transaction.TransactionDetails;
import io.marketplace.services.chat.model.transaction.VerifiedTransactionResult;
import io.marketplace.services.chat.model.transfer.TransferDraftState;
import io.marketplace.services.chat.service.transfer.DraftActions;
import io.marketplace.services.chat.utils.Json;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Every mutation locks the session row. No transaction spans remote HTTP work. */
@Repository
@Slf4j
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

    private Chat sessionForCustomer(String id, String customerId, boolean lock) {
        ChatSessionEntity row =
                (lock ? sessions.findByIdForUpdate(id) : sessions.findById(id))
                        .orElseThrow(() -> ApiException.missing(messageService));
        if (!Objects.equals(row.getCustomerId(), customerId)
                || !SessionState.isActive(row.getState()))
            throw ApiException.missing(messageService);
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
        return new Chat(current == null ? 0 : current.getVersion(), row.getCurrentDraftId(), draft);
    }

    public OpenChatResponse open(String customerId) {
        return tx.execute(
                status -> {
                    if (!config.isEnabled()) throw unavailable();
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
        if (TurnState.FAILED.name().equals(old.getState())) throw failedTurn();
        return TurnState.COMPLETE.name().equals(old.getState())
                ? stored.replay(old.getReplayJson())
                : null;
    }

    public Started start(String chat, String customerId, MessageRequest payload, String hash) {
        return tx.execute(
                status -> {
                    Chat row = sessionForCustomer(chat, customerId, true);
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
                                    stored.replay(old.getReplayJson()));
                        if (TurnState.FAILED.name().equals(old.getState())) throw failedTurn();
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
                                stored.message(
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
        return tx.execute(
                status -> {
                    Chat row = sessionForCustomer(chat, customerId, true);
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
                    ChatMessage assistant =
                            message(
                                    chat,
                                    RoleEnum.SAMI,
                                    null,
                                    processed.text(),
                                    null,
                                    draft == null ? null : ChatResponses.draft(draft));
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
        return previous != null
                && json.mapper.valueToTree(previous).equals(json.mapper.valueToTree(current));
    }

    /**
     * Reserve typed edits without inventing a USER message. Banking work follows outside this
     * transaction.
     */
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
                    Chat row = sessionForCustomer(chat, customerId, true);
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
                                    stored.replay(old.getReplayJson()));
                        if (TurnState.FAILED.name().equals(old.getState())) throw failedTurn();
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
                    new DraftActions(messageService).validateChanges(changes, row.draft.taskType());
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
                        turn.lifecycle("EDIT_DRAFT", null);
                        turns.saveAndFlush(turn);
                    }
                    return new Started(id, attempt, version, draft, null, row.draft, null);
                });
    }

    private static boolean editable(String status) {
        return DraftStatus.PENDING_INPUT.name().equals(status)
                || DraftStatus.PENDING_CONFIRM.name().equals(status);
    }

    /**
     * Result callbacks are also accepted for sessionForCustomer closed sessions; they never reopen
     * them.
     */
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
        return stored.replay(old.getReplayJson());
    }

    public SendResponse linkedResult(
            String chat, String draft, int version, String transactionKey) {
        var linked = turns.findByTransactionKey(transactionKey).orElse(null);
        if (linked == null) return null;
        if (!linked.getChatId().equals(chat)
                || !Objects.equals(linked.getBaseDraftId(), draft)
                || linked.getBaseVersion() != version)
            throw new ApiException(
                    409,
                    ErrorCode.TRANSACTION_ALREADY_LINKED,
                    "Transaction already belongs to another draft.",
                    false);
        return stored.replay(linked.getReplayJson());
    }

    public DraftView executedSnapshot(String chat, String customerId, String draft, int version) {
        resultSessionForCustomer(chat, customerId, false);
        drafts.findByDraftIdAndChatId(draft, chat)
                .orElseThrow(() -> ApiException.missing(messageService));
        // Historical approved versions already live in immutable SAMI snapshots; no fifth table.
        long time = Long.MAX_VALUE;
        String id = "";
        while (true) {
            var page = messages.before(chat, time, id, PageRequest.of(0, 100));
            for (var message : page) {
                var snapshot = stored.message(message).getDraft();
                if (snapshot != null
                        && ChatResponses.draftId(snapshot).equals(draft)
                        && ChatResponses.version(snapshot) == version) {
                    String state =
                            snapshot instanceof TransferDraft transfer
                                    ? transfer.getStatus()
                                    : ((TopupDraft) snapshot).getStatus();
                    if (!DraftStatus.PENDING_CONFIRM.name().equals(state)) throw resultMismatch();
                    return snapshot;
                }
            }
            if (page.size() < 100) throw resultMismatch();
            var last = page.getLast();
            time = last.getCreatedAt();
            id = last.getMessageId();
        }
    }

    public SendResponse commitResult(
            String chat,
            String customerId,
            String draft,
            UpdateDraftResultRequest request,
            String hash,
            VerifiedTransactionResult verified) {
        return tx.execute(
                status -> {
                    var session = resultSessionForCustomer(chat, customerId, true);
                    var replay = resultReplay(chat, customerId, request.getRequestId(), hash);
                    if (replay != null) return replay;
                    var approved =
                            executedSnapshot(chat, customerId, draft, request.getExecutedVersion());
                    if (verified == null
                            || !Objects.equals(customerId, verified.customerId())
                            || !Objects.equals(request.getTransactionId(), verified.transactionId())
                            || !Objects.equals(
                                    TransactionDetails.from(approved), verified.executed()))
                        throw resultMismatch();
                    if (!Set.of("SUCCEEDED", "FAILED")
                            .contains(Objects.toString(verified.status(), "")))
                        throw new ApiException(
                                409,
                                ErrorCode.TRANSACTION_NOT_FINAL,
                                "Transaction has no final result yet.",
                                true);
                    String key = approved.getTaskType() + ":" + verified.transactionId();
                    var linked = turns.findByTransactionKey(key).orElse(null);
                    if (linked != null) {
                        if (!linked.getChatId().equals(chat)
                                || !Objects.equals(linked.getBaseDraftId(), draft)
                                || linked.getBaseVersion() != request.getExecutedVersion())
                            throw new ApiException(
                                    409,
                                    ErrorCode.TRANSACTION_ALREADY_LINKED,
                                    "Transaction already belongs to another draft.",
                                    false);
                        return stored.replay(linked.getReplayJson());
                    }
                    var entity =
                            drafts.findByDraftIdAndChatId(draft, chat)
                                    .orElseThrow(() -> ApiException.missing(messageService));
                    var current = stored.draft(entity.getBodyJson());
                    if (Set.of("SUCCEEDED", "FAILED").contains(current.status()))
                        throw resultMismatch();
                    if (turns.existsByChatIdAndBaseDraftIdAndState(
                            chat, draft, TurnState.PENDING.name()))
                        throw ApiException.pending(messageService);
                    TaskDraft terminal =
                            fromSnapshot(approved)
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
                                ChatResponses.draft(
                                        stored.draft(
                                                drafts.findByDraftIdAndChatId(
                                                                session.getCurrentDraftId(), chat)
                                                        .orElseThrow()
                                                        .getBodyJson()));
                    Long amount =
                            approved instanceof TransferDraft transfer
                                    ? transfer.getAmount()
                                    : ((TopupDraft) approved).getAmount();
                    var receipt =
                            new TransactionReceipt(
                                            draft,
                                            request.getExecutedVersion(),
                                            TransactionReceipt.TaskTypeEnum.fromValue(
                                                    approved.getTaskType()),
                                            verified.transactionId(),
                                            TransactionReceipt.StatusEnum.fromValue(
                                                    verified.status()),
                                            amount,
                                            verified.completedAt() == null
                                                    ? null
                                                    : OffsetDateTime.parse(verified.completedAt())
                                                            .withOffsetSameInstant(ZoneOffset.UTC))
                                    .simulated(verified.simulated());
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
                                    receipt);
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
                    turn.lifecycle("UPDATE_RESULT", key);
                    turns.saveAndFlush(turn);
                    if (turns.complete(
                                    turn.getTurnId(), turn.getAttemptToken(), json.write(response))
                            != 1) throw ApiException.pending(messageService);
                    return response;
                });
    }

    private TaskDraft fromSnapshot(DraftView view) {
        if (view instanceof TransferDraft d)
            return TransferDraftState.builder()
                    .draftId(d.getDraftId())
                    .version(d.getVersion())
                    .status(d.getStatus())
                    .sourceAccount(ChatResponses.storedSource(d.getSourceAccount()))
                    .bank(
                            d.getTargetBank() == null
                                    ? null
                                    : new BankInfo(
                                            d.getTargetBank().getCode(),
                                            d.getTargetBank().getName()))
                    .account(d.getTargetAccount())
                    .beneficiaryName(d.getBeneficiaryName())
                    .amount(d.getAmount())
                    .reference(d.getTransferContent())
                    .build();
        var d = (TopupDraft) view;
        return MobileTopupDraft.builder()
                .draftId(d.getDraftId())
                .version(d.getVersion())
                .status(d.getStatus())
                .sourceAccount(ChatResponses.storedSource(d.getSourceAccount()))
                .phoneNumber(d.getPhoneNumber())
                .providerCode(d.getProviderCode())
                .providerName(d.getProviderName())
                .amount(d.getAmount())
                .fee(d.getFee())
                .totalAmount(d.getTotalAmount())
                .build();
    }

    private static ApiException resultMismatch() {
        return new ApiException(
                409,
                ErrorCode.TRANSACTION_MISMATCH,
                "Verified result does not match the approved draft.",
                false);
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
                ChatResponses.message(
                        role == RoleEnum.USER ? client : Json.id(),
                        role,
                        Instant.ofEpochMilli(now).toString(),
                        text,
                        attachment,
                        draft,
                        receipt);
        messages.saveAndFlush(
                ChatMessageEntity.builder()
                        .messageId(value.getMessageId())
                        .chatId(chat)
                        .createdAt(now)
                        .bodyJson(json.write(value))
                        .build());
        return value;
    }

    public HistoryPage history(String chat, String customerId, int limit, String cursor) {
        sessionForCustomer(chat, customerId, false);
        if (limit < 1 || limit > 100)
            throw ApiException.bad(messageService.getMessage("history.limit_range"));
        long before = Long.MAX_VALUE;
        String beforeId = "";
        if (cursor != null) {
            try {
                String decoded =
                        new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
                String[] parts = decoded.split(":", -1);
                if (parts.length != 4 || !parts[0].equals("v2") || !parts[1].equals(chat))
                    throw new IllegalArgumentException();
                before = Long.parseLong(parts[2]);
                beforeId = parts[3];
                if (before < 0
                        || !messages.existsByMessageIdAndChatIdAndCreatedAt(beforeId, chat, before))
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
        List<ChatMessage> items = rows.stream().map(stored::message).toList();
        String next =
                more
                        ? Base64.getUrlEncoder()
                                .withoutPadding()
                                .encodeToString(
                                        ("v2:"
                                                        + chat
                                                        + ":"
                                                        + rows.getFirst().getCreatedAt()
                                                        + ":"
                                                        + rows.getFirst().getMessageId())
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
                "Lượt đã kết thúc lỗi. Hãy gửi yêu cầu mới với ID mới.",
                false);
    }
}
