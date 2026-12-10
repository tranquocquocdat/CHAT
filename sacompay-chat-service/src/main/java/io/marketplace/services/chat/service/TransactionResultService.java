package io.marketplace.services.chat.service;

import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.exception.LocalizedApiException;
import io.marketplace.services.chat.model.api.DraftView;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.model.api.UpdateDraftResultRequest;
import io.marketplace.services.chat.repository.TransactionResultRepository;
import io.marketplace.services.chat.utils.Json;

import lombok.RequiredArgsConstructor;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TransactionResultService {
    private final TransactionResultRepository transactionResultRepository;

    private final Json json;

    public SendResponse sync(
            String chatId, String draft, String customerId, UpdateDraftResultRequest request) {
        LifecycleRequests.validate(request.getRequestId(), request.getExecutedVersion());
        if (request.getTransactionId() == null
                || request.getTransactionId().isBlank()
                || request.getTransactionId().length() > ChatProtocol.TRANSACTION_ID_LIMIT) {
            throw LocalizedApiException.badRequest("wire.transaction_id_required");
        }
        if (request.getStatus() == null) {
            throw LocalizedApiException.badRequest("wire.required_field");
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
        String transactionKey = approved.getTaskType() + ":" + request.getTransactionId();
        SendResponse linked =
                transactionResultRepository.linkedResult(
                        chatId, draft, request.getExecutedVersion(), transactionKey);
        if (linked != null) {
            return linked;
        }
        try {
            return transactionResultRepository.commitResult(
                    chatId, customerId, approved, request, hash);
        } catch (DataIntegrityViolationException conflict) {
            linked =
                    transactionResultRepository.linkedResult(
                            chatId, draft, request.getExecutedVersion(), transactionKey);
            if (linked != null) {
                return linked;
            }
            throw conflict;
        }
    }
}
