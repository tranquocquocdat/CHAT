package io.marketplace.services.chat.repository;

import io.marketplace.services.chat.common.constant.AiContract;
import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.constant.SessionState;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.exception.ErrorCode;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.config.ChatConfiguration;
import io.marketplace.services.chat.entity.ChatMessageEntity;
import io.marketplace.services.chat.entity.ChatSessionEntity;
import io.marketplace.services.chat.entity.ChatTurnEntity;
import io.marketplace.services.chat.entity.TaskDraftEntity;
import io.marketplace.services.chat.feature.shared.TaskDraft;
import io.marketplace.services.chat.mapper.ChatMapper;
import io.marketplace.services.chat.model.api.Attachment;
import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.model.api.ChatMessage.RoleEnum;
import io.marketplace.services.chat.model.api.Config;
import io.marketplace.services.chat.model.api.DraftView;
import io.marketplace.services.chat.model.api.HistoryPage;
import io.marketplace.services.chat.model.api.OpenChatResponse;
import io.marketplace.services.chat.model.api.TransactionReceipt;
import io.marketplace.services.chat.utils.HistoryCursor;
import io.marketplace.services.chat.utils.HistoryCursor.Position;
import io.marketplace.services.chat.utils.Json;
import io.marketplace.services.chat.utils.TimeUtils;

import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class ChatRepository {
    record DraftState(int version, String draftId, TaskDraft draft) {}

    private final ChatSessionJpaRepository chatSessionJpaRepository;
    private final ChatMessageJpaRepository chatMessageJpaRepository;
    private final ChatTurnJpaRepository chatTurnJpaRepository;
    private final TaskDraftJpaRepository taskDraftJpaRepository;
    private final ChatMapper mapper;
    private final TransactionTemplate transactionTemplate;
    private final ChatConfiguration chatConfiguration;
    private final MessageService messageService;

    ChatSessionEntity findActiveSession(String chatId, String customerId) {
        return requireActiveSession(findOwnedSession(chatId, customerId));
    }

    ChatSessionEntity lockActiveSession(String chatId, String customerId) {
        return requireActiveSession(lockOwnedSession(chatId, customerId));
    }

    private ChatSessionEntity requireActiveSession(ChatSessionEntity session) {
        if (!SessionState.isActive(session.getState())) {
            throw ApiException.missing(messageService);
        }
        return session;
    }

    DraftState activeDraft(ChatSessionEntity session) {
        TaskDraftEntity current =
                session.getCurrentDraftId() == null
                        ? null
                        : taskDraftJpaRepository
                                .findByDraftIdAndChatId(
                                        session.getCurrentDraftId(), session.getChatId())
                                .orElseThrow(
                                        () ->
                                                new IllegalStateException(
                                                        "Invalid current draft ownership"));
        TaskDraft draft = current == null ? null : mapper.readDraft(current);
        if (current != null && !current.getTaskType().equals(draft.taskType().code())) {
            throw new IllegalStateException("Draft task type does not match stored document");
        }
        return new DraftState(
                current == null ? 0 : current.getVersion(), session.getCurrentDraftId(), draft);
    }

    public OpenChatResponse open(String customerId, String userName) {
        return transactionTemplate.execute(
                status -> {
                    if (!chatConfiguration.isEnabled()) {
                        throw new ApiException(
                                ErrorCode.SERVICE_UNAVAILABLE,
                                ErrorCode.SAMI_UNAVAILABLE,
                                messageService.getBilingual("service.unavailable"),
                                true);
                    }
                    String chatId = Json.id();
                    chatSessionJpaRepository.saveAndFlush(
                            ChatSessionEntity.builder()
                                    .chatId(chatId)
                                    .customerId(customerId)
                                    .userName(userName)
                                    .build());
                    ChatMessage greeting =
                            message(
                                    chatId,
                                    RoleEnum.SAMI,
                                    null,
                                    messageService.getMessage("greeting.welcome"),
                                    null,
                                    null);
                    return new OpenChatResponse(
                            chatId,
                            List.of(greeting),
                            new Config(
                                    chatConfiguration.isImageEnabled(),
                                    chatConfiguration.imageLimit(),
                                    ChatProtocol.TEXT_LIMIT));
                });
    }

    public void close(String chatId, String customerId) {
        transactionTemplate.executeWithoutResult(
                status -> {
                    lockActiveSession(chatId, customerId);
                    chatTurnJpaRepository.failPending(chatId);
                    chatSessionJpaRepository.closeSession(chatId);
                });
    }

    public Attachment imageAttachment(String chatId, String customerId, String messageId) {
        findActiveSession(chatId, customerId);
        ChatMessage message =
                mapper.message(
                        chatMessageJpaRepository
                                .findByMessageIdAndChatId(messageId, chatId)
                                .orElseThrow(() -> ApiException.missing(messageService)));
        Attachment attachment = message.getAttachment();
        if (attachment == null || attachment.getUrl() == null) {
            throw ApiException.missing(messageService);
        }
        return attachment;
    }

    ChatSessionEntity findOwnedSession(String chatId, String customerId) {
        ChatSessionEntity session =
                chatSessionJpaRepository
                        .findById(chatId)
                        .orElseThrow(() -> ApiException.missing(messageService));
        return requireOwner(session, customerId);
    }

    ChatSessionEntity lockOwnedSession(String chatId, String customerId) {
        ChatSessionEntity session =
                chatSessionJpaRepository
                        .findByIdForUpdate(chatId)
                        .orElseThrow(() -> ApiException.missing(messageService));
        return requireOwner(session, customerId);
    }

    private ChatSessionEntity requireOwner(ChatSessionEntity session, String customerId) {
        if (!Objects.equals(customerId, session.getCustomerId())) {
            throw ApiException.missing(messageService);
        }
        return session;
    }

    ChatMessage message(
            String chatId,
            RoleEnum role,
            String clientMessageId,
            String text,
            Attachment attachment,
            DraftView draft) {
        return message(chatId, role, clientMessageId, text, attachment, draft, null);
    }

    ChatMessage message(
            String chatId,
            RoleEnum role,
            String clientMessageId,
            String text,
            Attachment attachment,
            DraftView draft,
            TransactionReceipt transactionReceipt) {
        Long latestCreatedAt = chatMessageJpaRepository.latestTimestamp(chatId);
        long createdAtMillis =
                TimeUtils.nextTimestampMillis(TimeUtils.nowMillis(), latestCreatedAt);
        ChatMessage chatMessage =
                ChatMapper.message(
                        role == RoleEnum.USER ? clientMessageId : Json.id(),
                        role,
                        TimeUtils.toIsoUtc(createdAtMillis),
                        text,
                        attachment,
                        draft,
                        transactionReceipt);
        chatMessageJpaRepository.saveAndFlush(mapper.messageEntity(chatId, chatMessage));
        return chatMessage;
    }

    public List<ChatMessage> previousMessages(
            String chatId, String customerId, ChatMessage current) {
        findActiveSession(chatId, customerId);
        List<ChatMessageEntity> messageEntities =
                chatMessageJpaRepository.before(
                        chatId,
                        TimeUtils.toEpochMillis(current.getCreatedAt()),
                        current.getMessageId(),
                        PageRequest.of(0, AiContract.HISTORY_SCAN_LIMIT));
        return messageEntities.stream().map(mapper::message).toList();
    }

    public HistoryPage history(String chatId, String customerId, int limit, String cursor) {
        findActiveSession(chatId, customerId);
        if (limit < 1 || limit > 100) {
            throw ApiException.bad(messageService.getMessage("history.limit_range"));
        }
        long beforeCreatedAt = Long.MAX_VALUE;
        String beforeMessageId = "";
        if (cursor != null) {
            try {
                Position position = HistoryCursor.decode(cursor, chatId);
                beforeCreatedAt = position.createdAt();
                beforeMessageId = position.messageId();
                if (!chatMessageJpaRepository.existsByMessageIdAndChatIdAndCreatedAt(
                        beforeMessageId, chatId, beforeCreatedAt)) {
                    throw new IllegalArgumentException();
                }
            } catch (IllegalArgumentException e) {
                throw new ApiException(
                        ErrorCode.BAD_REQUEST,
                        ErrorCode.INVALID_CURSOR,
                        messageService.getMessage("history.invalid_cursor"),
                        false);
            }
        }
        List<ChatMessageEntity> messageEntities =
                new ArrayList<>(
                        chatMessageJpaRepository.before(
                                chatId,
                                beforeCreatedAt,
                                beforeMessageId,
                                PageRequest.of(0, limit + 1)));
        boolean hasMore = messageEntities.size() > limit;
        if (hasMore) {
            messageEntities.removeLast();
        }
        Collections.reverse(messageEntities);
        List<ChatMessage> messages = messageEntities.stream().map(mapper::message).toList();
        String nextCursor =
                hasMore
                        ? HistoryCursor.encode(
                                chatId,
                                messageEntities.getFirst().getCreatedAt(),
                                messageEntities.getFirst().getMessageId())
                        : null;
        return new HistoryPage(messages, nextCursor, hasMore);
    }

    void checkHash(String payloadHash, ChatTurnEntity existingTurn) {
        if (!payloadHash.equals(existingTurn.getPayloadHash())) {
            throw new ApiException(
                    ErrorCode.CONFLICT,
                    ErrorCode.IDEMPOTENCY_CONFLICT,
                    messageService.getMessage("idempotency.conflict"),
                    false);
        }
    }
}
