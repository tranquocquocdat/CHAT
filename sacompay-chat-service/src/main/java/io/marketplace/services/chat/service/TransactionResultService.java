package io.marketplace.services.chat.service;

import io.marketplace.services.chat.client.transaction.TransactionResultClient;
import io.marketplace.services.chat.client.transaction.response.VerifiedTransactionResult;
import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.exception.ErrorCode;
import io.marketplace.services.chat.common.exception.LocalizedApiException;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.model.api.UpdateDraftResultRequest;
import io.marketplace.services.chat.repository.ChatRepository;
import io.marketplace.services.chat.utils.Json;

import lombok.RequiredArgsConstructor;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.Arrays;

@Service
@RequiredArgsConstructor
public class TransactionResultService {
    private final ChatRepository repository;
    private final TransactionResultClient client;
    private final Json json;

    public SendResponse sync(
            String chat, String draft, String customerId, UpdateDraftResultRequest request) {
        LifecycleRequests.validate(request.getRequestId(), request.getExecutedVersion());
        if (request.getTransactionId() == null
                || request.getTransactionId().isBlank()
                || request.getTransactionId().length() > ChatProtocol.TRANSACTION_ID_LIMIT)
            throw LocalizedApiException.badRequest("wire.transaction_id_required");
        String hash =
                LifecycleRequests.hash(
                        json, ChatProtocol.OPERATION_UPDATE_RESULT, chat, draft, request);
        var replay = repository.resultReplay(chat, customerId, request.getRequestId(), hash);
        if (replay != null) return replay;
        var approved =
                repository.executedSnapshot(chat, customerId, draft, request.getExecutedVersion());
        var type =
                Arrays.stream(TaskType.values())
                        .filter(t -> t.code().equals(approved.getTaskType()))
                        .findFirst()
                        .orElseThrow();
        var linked =
                repository.linkedResult(
                        chat,
                        draft,
                        request.getExecutedVersion(),
                        type.code() + ":" + request.getTransactionId());
        if (linked != null) return linked;
        VerifiedTransactionResult verified;
        try {
            verified = client.lookup(type, request.getTransactionId());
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
            return repository.commitResult(chat, customerId, approved, request, hash, verified);
        } catch (DataIntegrityViolationException conflict) {
            linked =
                    repository.linkedResult(
                            chat,
                            draft,
                            request.getExecutedVersion(),
                            type.code() + ":" + request.getTransactionId());
            if (linked != null) return linked;
            throw conflict;
        }
    }
}
