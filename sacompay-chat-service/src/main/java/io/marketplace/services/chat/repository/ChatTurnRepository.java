package io.marketplace.services.chat.repository;

import io.marketplace.services.chat.client.storage.StoredImage;
import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.constant.DraftStatus;
import io.marketplace.services.chat.common.constant.TurnState;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.exception.ErrorCode;
import io.marketplace.services.chat.common.exception.LocalizedApiException;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.config.ChatConfiguration;
import io.marketplace.services.chat.entity.ChatTurnEntity;
import io.marketplace.services.chat.entity.MessageKey;
import io.marketplace.services.chat.feature.shared.ProcessedTurn;
import io.marketplace.services.chat.feature.shared.TaskDraft;
import io.marketplace.services.chat.mapper.ChatMapper;
import io.marketplace.services.chat.model.api.Attachment;
import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.model.api.ChatMessage.RoleEnum;
import io.marketplace.services.chat.model.api.DraftChanges;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.repository.ChatRepository.DraftState;
import io.marketplace.services.chat.service.validation.DraftActions;
import io.marketplace.services.chat.utils.Json;
import io.marketplace.services.chat.utils.TimeUtils;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;

@Repository
@RequiredArgsConstructor
public class ChatTurnRepository {
    public record StartedTurn(
            String turnId,
            String attemptToken,
            int baseVersion,
            String baseDraftId,
            ChatMessage user,
            TaskDraft draft,
            SendResponse replay) {}

    private final ChatSessionJpaRepository chatSessionJpaRepository;
    private final ChatMessageJpaRepository chatMessageJpaRepository;
    private final ChatTurnJpaRepository chatTurnJpaRepository;
    private final TaskDraftJpaRepository taskDraftJpaRepository;
    private final Json json;
    private final ChatMapper mapper;
    private final TransactionTemplate transactionTemplate;
    private final ChatConfiguration chatConfiguration;
    private final MessageService messageService;
    private final DraftActions draftActions;
    private final ChatRepository chatRepository;

    public SendResponse replay(
            String chatId, String customerId, String clientMessageId, String payloadHash) {
        chatRepository.findActiveSession(chatId, customerId);
        ChatTurnEntity existingTurn =
                chatTurnJpaRepository
                        .findByChatIdAndClientMessageId(chatId, clientMessageId)
                        .orElse(null);
        if (existingTurn == null) {
            return null;
        }
        chatRepository.checkHash(payloadHash, existingTurn);
        if (TurnState.FAILED.name().equals(existingTurn.getState())) {
            throw new LocalizedApiException(
                    ErrorCode.CONFLICT, ErrorCode.TURN_FAILED, "exception.turn_failed");
        }
        return TurnState.COMPLETE.name().equals(existingTurn.getState())
                ? mapper.replay(existingTurn.getReplayJson())
                : null;
    }

    public StartedTurn start(
            String chatId, String customerId, MessageRequest messageRequest, String payloadHash) {
        return transactionTemplate.execute(
                status -> {
                    DraftState draftState =
                            chatRepository.activeDraft(
                                    chatRepository.lockActiveSession(chatId, customerId));
                    String clientMessageId = messageRequest.getClientMessageId(),
                            attemptToken = Json.id();
                    long now = TimeUtils.nowMillis();
                    ChatTurnEntity existingTurn =
                            chatTurnJpaRepository
                                    .findByChatIdAndClientMessageId(chatId, clientMessageId)
                                    .orElse(null);
                    if (existingTurn != null) {
                        chatRepository.checkHash(payloadHash, existingTurn);
                        if (TurnState.COMPLETE.name().equals(existingTurn.getState())) {
                            return new StartedTurn(
                                    null,
                                    null,
                                    draftState.version(),
                                    draftState.draftId(),
                                    null,
                                    draftState.draft(),
                                    mapper.replay(existingTurn.getReplayJson()));
                        }
                        if (TurnState.FAILED.name().equals(existingTurn.getState())) {
                            throw new LocalizedApiException(
                                    ErrorCode.CONFLICT,
                                    ErrorCode.TURN_FAILED,
                                    "exception.turn_failed");
                        }
                        if (existingTurn.getDeadline() >= now) {
                            throw ApiException.pending(messageService);
                        }
                        if (!Objects.equals(existingTurn.getBaseDraftId(), draftState.draftId())
                                || existingTurn.getBaseVersion() != draftState.version()) {
                            throw new ApiException(
                                    ErrorCode.CONFLICT,
                                    ErrorCode.TURN_OBSOLETE,
                                    messageService.getMessage("turn.obsolete"),
                                    false);
                        }
                        if (chatTurnJpaRepository.takeOver(
                                        existingTurn.getTurnId(),
                                        attemptToken,
                                        now + chatConfiguration.turnTimeoutMs(),
                                        now,
                                        draftState.draftId(),
                                        draftState.version())
                                != 1) {
                            throw ApiException.pending(messageService);
                        }
                        ChatMessage userMessage =
                                mapper.message(
                                        chatMessageJpaRepository
                                                .findByMessageIdAndChatId(
                                                        existingTurn.getUserMessageId(), chatId)
                                                .orElseThrow());
                        return new StartedTurn(
                                existingTurn.getTurnId(),
                                attemptToken,
                                draftState.version(),
                                draftState.draftId(),
                                userMessage,
                                draftState.draft(),
                                null);
                    }
                    if (chatTurnJpaRepository.existsByChatIdAndState(
                            chatId, TurnState.PENDING.name())) {
                        throw ApiException.pending(messageService);
                    }
                    if (chatMessageJpaRepository.existsById(
                            new MessageKey(chatId, clientMessageId))) {
                        throw new ApiException(
                                ErrorCode.CONFLICT,
                                ErrorCode.IDEMPOTENCY_CONFLICT,
                                messageService.getMessage("idempotency.conflict"),
                                false);
                    }
                    Attachment attachment =
                            messageRequest.getImage() == null
                                    ? null
                                    : new Attachment(
                                            messageRequest.getImage().getMediaType().getValue());
                    ChatMessage userMessage =
                            chatRepository.message(
                                    chatId,
                                    RoleEnum.USER,
                                    clientMessageId,
                                    messageRequest.getText(),
                                    attachment,
                                    null);
                    String turnId = Json.id();
                    chatTurnJpaRepository.saveAndFlush(
                            ChatTurnEntity.builder()
                                    .turnId(turnId)
                                    .chatId(chatId)
                                    .clientMessageId(clientMessageId)
                                    .payloadHash(payloadHash)
                                    .attemptToken(attemptToken)
                                    .deadline(now + chatConfiguration.turnTimeoutMs())
                                    .baseDraftId(draftState.draftId())
                                    .baseVersion(draftState.version())
                                    .userMessageId(userMessage.getMessageId())
                                    .build());
                    return new StartedTurn(
                            turnId,
                            attemptToken,
                            draftState.version(),
                            draftState.draftId(),
                            userMessage,
                            draftState.draft(),
                            null);
                });
    }

    public SendResponse finish(
            String chatId,
            String customerId,
            StartedTurn startedTurn,
            ProcessedTurn processedTurn) {
        return finish(chatId, customerId, startedTurn, processedTurn, null);
    }

    public SendResponse finish(
            String chatId,
            String customerId,
            StartedTurn startedTurn,
            ProcessedTurn processedTurn,
            StoredImage storedImage) {
        return transactionTemplate.execute(
                status -> {
                    DraftState draftState =
                            chatRepository.activeDraft(
                                    chatRepository.lockActiveSession(chatId, customerId));
                    long match =
                            chatTurnJpaRepository.countValidCompletion(
                                    startedTurn.turnId,
                                    startedTurn.attemptToken,
                                    TimeUtils.nowMillis(),
                                    draftState.version(),
                                    draftState.draftId());
                    if (match != 1
                            || draftState.version() != startedTurn.baseVersion
                            || !Objects.equals(draftState.draftId(), startedTurn.baseDraftId)) {
                        throw ApiException.pending(messageService);
                    }
                    if (storedImage != null && startedTurn.user != null) {
                        startedTurn.user.getAttachment().setUrl(storedImage.url());
                        if (chatMessageJpaRepository.updateBody(
                                        chatId,
                                        startedTurn.user.getMessageId(),
                                        json.write(startedTurn.user))
                                != 1) {
                            throw ApiException.pending(messageService);
                        }
                    }
                    TaskDraft draft =
                            processedTurn.draft() == null && !processedTurn.closeDraft()
                                    ? draftState.draft()
                                    : processedTurn.draft();
                    if (processedTurn.closeDraft() && draftState.draft() != null) {
                        TaskDraft closed =
                                draftState
                                        .draft()
                                        .withVersion(draftState.version() + 1)
                                        .withStatus(DraftStatus.CLOSED.name());
                        if (taskDraftJpaRepository.updateDraft(
                                        draftState.draftId(),
                                        chatId,
                                        draftState.version(),
                                        draftState.version() + 1,
                                        json.write(closed))
                                != 1) {
                            throw ApiException.pending(messageService);
                        }
                        chatSessionJpaRepository.pointToDraft(chatId, null);
                    }
                    if (draft != null && !sameDraft(draftState.draft(), draft)) {
                        String draftId = draft.draftId();
                        boolean sameDraftId = Objects.equals(draftId, draftState.draftId());
                        if (sameDraftId && draft.taskType() != draftState.draft().taskType()) {
                            throw ApiException.stale(messageService);
                        }
                        int nextVersion = sameDraftId ? draftState.version() + 1 : 1;
                        draft = draft.withVersion(nextVersion);
                        if (sameDraftId) {
                            if (taskDraftJpaRepository.updateDraft(
                                            draftId,
                                            chatId,
                                            draftState.version(),
                                            nextVersion,
                                            json.write(draft))
                                    != 1) {
                                throw ApiException.pending(messageService);
                            }
                        } else {
                            taskDraftJpaRepository.saveAndFlush(mapper.draftEntity(chatId, draft));
                            chatSessionJpaRepository.pointToDraft(chatId, draftId);
                        }
                    }
                    ChatMessage assistantMessage =
                            chatRepository.message(
                                    chatId,
                                    RoleEnum.SAMI,
                                    null,
                                    processedTurn.text(),
                                    null,
                                    draft == null ? null : ChatMapper.draft(draft));
                    SendResponse response =
                            new SendResponse(
                                    chatId,
                                    startedTurn.user == null
                                            ? List.of(assistantMessage)
                                            : List.of(startedTurn.user, assistantMessage));
                    if (chatTurnJpaRepository.complete(
                                    startedTurn.turnId,
                                    startedTurn.attemptToken,
                                    json.write(response))
                            != 1) {
                        throw ApiException.pending(messageService);
                    }
                    return response;
                });
    }

    private boolean sameDraft(TaskDraft previous, TaskDraft current) {
        return previous != null && previous.equals(current);
    }

    public StartedTurn startEdit(
            String chatId,
            String customerId,
            String draftId,
            String requestId,
            int expectedVersion,
            String payloadHash,
            DraftChanges changes) {
        return transactionTemplate.execute(
                status -> {
                    DraftState draftState =
                            chatRepository.activeDraft(
                                    chatRepository.lockActiveSession(chatId, customerId));
                    ChatTurnEntity existingTurn =
                            chatTurnJpaRepository
                                    .findByChatIdAndClientMessageId(chatId, requestId)
                                    .orElse(null);
                    long now = TimeUtils.nowMillis();
                    String attemptToken = Json.id();
                    if (existingTurn != null) {
                        chatRepository.checkHash(payloadHash, existingTurn);
                        if (TurnState.COMPLETE.name().equals(existingTurn.getState())) {
                            return new StartedTurn(
                                    null,
                                    null,
                                    draftState.version(),
                                    draftState.draftId(),
                                    null,
                                    draftState.draft(),
                                    mapper.replay(existingTurn.getReplayJson()));
                        }
                        if (TurnState.FAILED.name().equals(existingTurn.getState())) {
                            throw new LocalizedApiException(
                                    ErrorCode.CONFLICT,
                                    ErrorCode.TURN_FAILED,
                                    "exception.turn_failed");
                        }
                        if (existingTurn.getDeadline() >= now) {
                            throw ApiException.pending(messageService);
                        }
                        if (!Objects.equals(existingTurn.getBaseDraftId(), draftState.draftId())
                                || existingTurn.getBaseVersion() != draftState.version()) {
                            throw ApiException.stale(messageService);
                        }
                        if (chatTurnJpaRepository.takeOver(
                                        existingTurn.getTurnId(),
                                        attemptToken,
                                        now + chatConfiguration.turnTimeoutMs(),
                                        now,
                                        draftState.draftId(),
                                        draftState.version())
                                != 1) {
                            throw ApiException.pending(messageService);
                        }
                    }
                    if (draftState.draft() == null
                            || !Objects.equals(draftId, draftState.draftId())
                            || draftState.version() != expectedVersion
                            || !editable(draftState.draft().status())) {
                        throw ApiException.stale(messageService);
                    }
                    draftActions.validateChanges(changes, draftState.draft().taskType());
                    if (existingTurn == null
                            && chatTurnJpaRepository.existsByChatIdAndState(
                                    chatId, TurnState.PENDING.name())) {
                        throw ApiException.pending(messageService);
                    }
                    String turnId = existingTurn == null ? Json.id() : existingTurn.getTurnId();
                    if (existingTurn == null) {
                        ChatTurnEntity turnEntity =
                                ChatTurnEntity.builder()
                                        .turnId(turnId)
                                        .chatId(chatId)
                                        .clientMessageId(requestId)
                                        .payloadHash(payloadHash)
                                        .attemptToken(attemptToken)
                                        .deadline(now + chatConfiguration.turnTimeoutMs())
                                        .baseDraftId(draftId)
                                        .baseVersion(expectedVersion)
                                        .build();
                        turnEntity.lifecycle(ChatProtocol.OPERATION_EDIT_DRAFT, null);
                        chatTurnJpaRepository.saveAndFlush(turnEntity);
                    }
                    return new StartedTurn(
                            turnId,
                            attemptToken,
                            expectedVersion,
                            draftId,
                            null,
                            draftState.draft(),
                            null);
                });
    }

    private static boolean editable(String status) {
        return DraftStatus.PENDING_INPUT.name().equals(status)
                || DraftStatus.PENDING_CONFIRM.name().equals(status);
    }
}
