package io.marketplace.services.chat.service;

import io.marketplace.services.chat.common.constant.ErrorCode;

import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.model.api.UpdateDraftResultRequest;
import io.marketplace.services.chat.model.transaction.TransactionDetails;
import io.marketplace.services.chat.model.transaction.VerifiedTransactionResult;
import io.marketplace.services.chat.repository.ChatRepository;
import io.marketplace.services.chat.service.client.transaction.TransactionResultClient;
import io.marketplace.services.chat.utils.Json;
import java.time.Instant;
import java.util.Arrays;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TransactionResultService {
    private final ChatRepository repository;
    private final TransactionResultClient client;
    private final Json json;

    @Value("${chat.transaction.demo-enabled:false}")
    private boolean demoEnabled;

    public SendResponse sync(
            String chat, String draft, String customerId, UpdateDraftResultRequest request) {
        LifecycleRequests.validate(request.getRequestId(), request.getExecutedVersion());
        if (request.getTransactionId() == null
                || request.getTransactionId().isBlank()
                || request.getTransactionId().length() > 128)
            throw ApiException.bad("transactionId is required (max 128 characters).");
        String hash = LifecycleRequests.hash(json, "UPDATE_RESULT", chat, draft, request);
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
            if (demoEnabled
                    && request.getTransactionId()
                            .matches(
                                    "DEMO-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
                verified =
                        new VerifiedTransactionResult(
                                customerId,
                                request.getTransactionId(),
                                TransactionDetails.from(approved),
                                "SUCCEEDED",
                                Instant.now().toString(),
                                true);
            } else verified = client.lookup(type, request.getTransactionId());
        } catch (ApiException error) {
            throw error;
        } catch (RuntimeException error) {
            throw new ApiException(
                    503,
                    ErrorCode.RESULT_LOOKUP_UNAVAILABLE,
                    "Unable to verify the transaction result.",
                    true);
        }
        try {
            return repository.commitResult(chat, customerId, draft, request, hash, verified);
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
