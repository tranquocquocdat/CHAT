package io.marketplace.services.chat.service;

import io.marketplace.services.chat.client.transaction.TransactionResultClient;
import io.marketplace.services.chat.client.transaction.response.VerifiedTransactionResult;
import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.exception.ErrorCode;
import io.marketplace.services.chat.common.exception.LocalizedApiException;
import io.marketplace.services.chat.model.api.DraftView;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.model.api.UpdateDraftResultRequest;
import io.marketplace.services.chat.repository.TransactionResultRepository;
import io.marketplace.services.chat.utils.Json;

import lombok.RequiredArgsConstructor;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.Arrays;

@Service
@RequiredArgsConstructor
public class TransactionResultService {
    private final TransactionResultRepository transactionResultRepository;
    private final TransactionResultClient transactionResultClient;
    private final Json json;

    public SendResponse sync(
            String chatId, String draft, String customerId, UpdateDraftResultRequest request) {
        LifecycleRequests.validate(request.getRequestId(), request.getExecutedVersion());
        if (request.getTransactionId() == null
                || request.getTransactionId().isBlank()
                || request.getTransactionId().length() > ChatProtocol.TRANSACTION_ID_LIMIT) {
            throw LocalizedApiException.badRequest("wire.transaction_id_required");
        }
        String hash =
                LifecycleRequests.hash(
                        json, ChatProtocol.OPERATION_UPDATE_RESULT, chatId, draft, request);
        SendResponse replay =
                transactionResultRepository.resultReplay(
                        chatId, customerId, request.getRequestId(), hash);
        if (replay != null) {
            return replay;
        }
        DraftView approved =
                transactionResultRepository.executedSnapshot(
                        chatId, customerId, draft, request.getExecutedVersion());
        TaskType type =
                Arrays.stream(TaskType.values())
                        .filter(t -> t.code().equals(approved.getTaskType()))
                        .findFirst()
                        .orElseThrow();
        SendResponse linked =
                transactionResultRepository.linkedResult(
                        chatId,
                        draft,
                        request.getExecutedVersion(),
                        type.code() + ":" + request.getTransactionId());
        if (linked != null) {
            return linked;
        }
        VerifiedTransactionResult verified;
        try {
            verified = transactionResultClient.lookup(type, request.getTransactionId());
        } catch (ApiException error) {
            throw error;
        } catch (RuntimeException error) {
            throw new LocalizedApiException(
                    ErrorCode.SERVICE_UNAVAILABLE,
                    ErrorCode.RESULT_LOOKUP_UNAVAILABLE,
                    "transaction.lookup_unavailable",
                    true);
        }
        try {
            return transactionResultRepository.commitResult(
                    chatId, customerId, approved, request, hash, verified);
        } catch (DataIntegrityViolationException conflict) {
            linked =
                    transactionResultRepository.linkedResult(
                            chatId,
                            draft,
                            request.getExecutedVersion(),
                            type.code() + ":" + request.getTransactionId());
            if (linked != null) {
                return linked;
            }
            throw conflict;
        }
    }
}
