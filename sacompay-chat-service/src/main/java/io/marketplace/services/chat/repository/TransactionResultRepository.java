package io.marketplace.services.chat.repository;

import io.marketplace.services.chat.client.transaction.response.VerifiedTransactionResult;
import io.marketplace.services.chat.client.transaction.response.component.TransactionDetails;
import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.constant.DraftStatus;
import io.marketplace.services.chat.common.constant.SessionState;
import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.common.constant.TurnState;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.exception.ErrorCode;
import io.marketplace.services.chat.common.exception.LocalizedApiException;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.entity.ChatMessageEntity;
import io.marketplace.services.chat.entity.ChatSessionEntity;
import io.marketplace.services.chat.entity.ChatTurnEntity;
import io.marketplace.services.chat.entity.TaskDraftEntity;
import io.marketplace.services.chat.feature.shared.TaskDraft;
import io.marketplace.services.chat.mapper.ChatMapper;
import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.model.api.ChatMessage.RoleEnum;
import io.marketplace.services.chat.model.api.DraftView;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.model.api.UpdateDraftResultRequest;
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
public class TransactionResultRepository {
    private final ChatSessionJpaRepository chatSessionJpaRepository;
    private final ChatMessageJpaRepository chatMessageJpaRepository;
    private final ChatTurnJpaRepository chatTurnJpaRepository;
    private final TaskDraftJpaRepository taskDraftJpaRepository;
    private final Json json;
    private final ChatMapper mapper;
    private final TransactionTemplate transactionTemplate;
    private final MessageService messageService;
    private final ChatRepository chatRepository;

    public SendResponse resultReplay(
            String chatId, String customerId, String requestId, String payloadHash) {
        chatRepository.findOwnedSession(chatId, customerId);
        ChatTurnEntity existingTurn =
                chatTurnJpaRepository
                        .findByChatIdAndClientMessageId(chatId, requestId)
                        .orElse(null);
        if (existingTurn == null) {
            return null;
        }
        chatRepository.checkHash(payloadHash, existingTurn);
        if (!TurnState.COMPLETE.name().equals(existingTurn.getState())) {
            throw ApiException.pending(messageService);
        }
        return mapper.replay(existingTurn.getReplayJson());
    }

    public SendResponse linkedResult(
            String chatId, String draftId, int executedVersion, String transactionKey) {
        ChatTurnEntity linkedTurn =
                chatTurnJpaRepository.findByTransactionKey(transactionKey).orElse(null);
        if (linkedTurn == null) {
            return null;
        }
        if (!linkedTurn.getChatId().equals(chatId)
                || !Objects.equals(linkedTurn.getBaseDraftId(), draftId)
                || linkedTurn.getBaseVersion() != executedVersion) {
            throw new LocalizedApiException(
                    ErrorCode.CONFLICT,
                    ErrorCode.TRANSACTION_ALREADY_LINKED,
                    "transaction.already_linked",
                    false);
        }
        return mapper.replay(linkedTurn.getReplayJson());
    }

    public DraftView executedSnapshot(
            String chatId, String customerId, String draftId, int executedVersion) {
        chatRepository.findOwnedSession(chatId, customerId);
        taskDraftJpaRepository
                .findByDraftIdAndChatId(draftId, chatId)
                .orElseThrow(() -> ApiException.missing(messageService));

        long beforeCreatedAt = Long.MAX_VALUE;
        String beforeMessageId = "";
        while (true) {
            List<ChatMessageEntity> page =
                    chatMessageJpaRepository.before(
                            chatId, beforeCreatedAt, beforeMessageId, PageRequest.of(0, 100));
            for (ChatMessageEntity message : page) {
                DraftView snapshot = mapper.message(message).getDraft();
                if (snapshot != null
                        && ChatMapper.draftId(snapshot).equals(draftId)
                        && ChatMapper.version(snapshot) == executedVersion) {
                    if (!DraftStatus.PENDING_CONFIRM.name().equals(ChatMapper.status(snapshot))) {
                        throw new LocalizedApiException(
                                ErrorCode.CONFLICT,
                                ErrorCode.TRANSACTION_MISMATCH,
                                "transaction.mismatch",
                                false);
                    }
                    return snapshot;
                }
            }
            if (page.size() < 100) {
                throw new LocalizedApiException(
                        ErrorCode.CONFLICT,
                        ErrorCode.TRANSACTION_MISMATCH,
                        "transaction.mismatch",
                        false);
            }
            ChatMessageEntity last = page.getLast();
            beforeCreatedAt = last.getCreatedAt();
            beforeMessageId = last.getMessageId();
        }
    }

    public SendResponse commitResult(
            String chatId,
            String customerId,
            DraftView approvedDraft,
            UpdateDraftResultRequest resultRequest,
            String payloadHash,
            VerifiedTransactionResult verifiedResult) {
        return transactionTemplate.execute(
                status -> {
                    ChatSessionEntity session = chatRepository.lockOwnedSession(chatId, customerId);
                    SendResponse replay =
                            resultReplay(
                                    chatId, customerId, resultRequest.getRequestId(), payloadHash);
                    if (replay != null) {
                        return replay;
                    }
                    String draftId = ChatMapper.draftId(approvedDraft);
                    if (ChatMapper.version(approvedDraft) != resultRequest.getExecutedVersion()
                            || !DraftStatus.PENDING_CONFIRM
                                    .name()
                                    .equals(ChatMapper.status(approvedDraft))) {
                        throw new LocalizedApiException(
                                ErrorCode.CONFLICT,
                                ErrorCode.TRANSACTION_MISMATCH,
                                "transaction.mismatch",
                                false);
                    }
                    if (verifiedResult == null
                            || !Objects.equals(customerId, verifiedResult.customerId())
                            || !Objects.equals(
                                    resultRequest.getTransactionId(),
                                    verifiedResult.transactionId())
                            || !Objects.equals(
                                    TransactionDetails.from(approvedDraft),
                                    verifiedResult.executed())) {
                        throw new LocalizedApiException(
                                ErrorCode.CONFLICT,
                                ErrorCode.TRANSACTION_MISMATCH,
                                "transaction.mismatch",
                                false);
                    }
                    if (!Set.of("SUCCEEDED", "FAILED")
                            .contains(Objects.toString(verifiedResult.status(), ""))) {
                        throw new LocalizedApiException(
                                ErrorCode.CONFLICT,
                                ErrorCode.TRANSACTION_NOT_FINAL,
                                "transaction.not_final",
                                true);
                    }
                    String transactionKey =
                            approvedDraft.getTaskType() + ":" + verifiedResult.transactionId();
                    ChatTurnEntity linkedTurn =
                            chatTurnJpaRepository.findByTransactionKey(transactionKey).orElse(null);
                    if (linkedTurn != null) {
                        if (!linkedTurn.getChatId().equals(chatId)
                                || !Objects.equals(linkedTurn.getBaseDraftId(), draftId)
                                || linkedTurn.getBaseVersion()
                                        != resultRequest.getExecutedVersion()) {
                            throw new LocalizedApiException(
                                    ErrorCode.CONFLICT,
                                    ErrorCode.TRANSACTION_ALREADY_LINKED,
                                    "transaction.already_linked",
                                    false);
                        }
                        return mapper.replay(linkedTurn.getReplayJson());
                    }
                    TaskDraftEntity draftEntity =
                            taskDraftJpaRepository
                                    .findByDraftIdAndChatId(draftId, chatId)
                                    .orElseThrow(() -> ApiException.missing(messageService));
                    if (!draftEntity.getTaskType().equals(approvedDraft.getTaskType())) {
                        throw new LocalizedApiException(
                                ErrorCode.CONFLICT,
                                ErrorCode.TRANSACTION_MISMATCH,
                                "transaction.mismatch",
                                false);
                    }
                    TaskDraft current = mapper.readDraft(draftEntity);
                    if (Set.of("SUCCEEDED", "FAILED").contains(current.status())) {
                        throw new LocalizedApiException(
                                ErrorCode.CONFLICT,
                                ErrorCode.TRANSACTION_MISMATCH,
                                "transaction.mismatch",
                                false);
                    }
                    if (chatTurnJpaRepository.existsByChatIdAndBaseDraftIdAndState(
                            chatId, draftId, TurnState.PENDING.name())) {
                        throw ApiException.pending(messageService);
                    }
                    TaskDraft terminalDraft =
                            ChatMapper.fromSnapshot(approvedDraft)
                                    .withStatus(verifiedResult.status())
                                    .withVersion(draftEntity.getVersion() + 1);
                    if (taskDraftJpaRepository.updateDraft(
                                    draftId,
                                    chatId,
                                    draftEntity.getVersion(),
                                    terminalDraft.version(),
                                    json.write(terminalDraft))
                            != 1) {
                        throw ApiException.pending(messageService);
                    }
                    DraftView activeDraft = null;
                    if (Objects.equals(session.getCurrentDraftId(), draftId)) {
                        chatSessionJpaRepository.pointToDraft(chatId, null);
                    } else if (SessionState.isActive(session.getState())
                            && session.getCurrentDraftId() != null) {
                        activeDraft =
                                ChatMapper.draft(
                                        mapper.readDraft(
                                                taskDraftJpaRepository
                                                        .findByDraftIdAndChatId(
                                                                session.getCurrentDraftId(), chatId)
                                                        .orElseThrow()));
                    }
                    ChatMessage resultMessage =
                            chatRepository.message(
                                    chatId,
                                    TaskType.TOPUP.code().equals(approvedDraft.getTaskType())
                                            ? RoleEnum.TOPUP_SYSTEM
                                            : RoleEnum.TRANSFER_SYSTEM,
                                    null,
                                    verifiedResult.status().equals("SUCCEEDED")
                                            ? messageService.getMessage(
                                                    TaskType.TOPUP
                                                                    .code()
                                                                    .equals(
                                                                            approvedDraft
                                                                                    .getTaskType())
                                                            ? "topup.succeeded"
                                                            : "transaction.succeeded")
                                            : messageService.getMessage(
                                                    TaskType.TOPUP
                                                                    .code()
                                                                    .equals(
                                                                            approvedDraft
                                                                                    .getTaskType())
                                                            ? "topup.failed"
                                                            : "transaction.failed"),
                                    null,
                                    activeDraft,
                                    ChatMapper.transaction(approvedDraft, verifiedResult));
                    SendResponse response = new SendResponse(chatId, List.of(resultMessage));
                    ChatTurnEntity resultTurn =
                            ChatTurnEntity.builder()
                                    .turnId(Json.id())
                                    .chatId(chatId)
                                    .clientMessageId(resultRequest.getRequestId())
                                    .payloadHash(payloadHash)
                                    .attemptToken(Json.id())
                                    .deadline(TimeUtils.nowMillis())
                                    .baseDraftId(draftId)
                                    .baseVersion(resultRequest.getExecutedVersion())
                                    .build();
                    resultTurn.lifecycle(ChatProtocol.OPERATION_UPDATE_RESULT, transactionKey);
                    chatTurnJpaRepository.saveAndFlush(resultTurn);
                    if (chatTurnJpaRepository.complete(
                                    resultTurn.getTurnId(),
                                    resultTurn.getAttemptToken(),
                                    json.write(response))
                            != 1) {
                        throw ApiException.pending(messageService);
                    }
                    return response;
                });
    }
}
