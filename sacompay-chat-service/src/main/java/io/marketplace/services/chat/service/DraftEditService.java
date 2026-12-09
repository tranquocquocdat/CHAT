package io.marketplace.services.chat.service;

import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.feature.shared.ProcessedTurn;
import io.marketplace.services.chat.feature.topup.TopupDraftState;
import io.marketplace.services.chat.feature.topup.TopupProcessor;
import io.marketplace.services.chat.feature.transfer.TransferDraftState;
import io.marketplace.services.chat.feature.transfer.TransferProcessor;
import io.marketplace.services.chat.model.api.EditDraftRequest;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.repository.ChatTurnRepository;
import io.marketplace.services.chat.repository.ChatTurnRepository.StartedTurn;
import io.marketplace.services.chat.utils.Json;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DraftEditService {
    private final ChatTurnRepository chatTurnRepository;
    private final TransferProcessor transferProcessor;
    private final TopupProcessor topupProcessor;
    private final Json json;

    public SendResponse edit(
            String chatId, String draft, String customerId, EditDraftRequest request) {
        LifecycleRequests.validate(request.getRequestId(), request.getVersion());
        String hash =
                LifecycleRequests.hash(
                        json, ChatProtocol.OPERATION_EDIT_DRAFT, chatId, draft, request);
        StartedTurn start =
                chatTurnRepository.startEdit(
                        chatId,
                        customerId,
                        draft,
                        request.getRequestId(),
                        request.getVersion(),
                        hash,
                        request.getChanges());
        if (start.replay() != null) {
            return start.replay();
        }
        ProcessedTurn result =
                switch (start.draft()) {
                    case TransferDraftState transfer ->
                            transferProcessor.edit(customerId, transfer, request.getChanges());
                    case TopupDraftState topup ->
                            topupProcessor.edit(customerId, topup, request.getChanges());
                    default -> throw new IllegalStateException("Unknown draft");
                };
        return chatTurnRepository.finish(chatId, customerId, start, result);
    }
}
