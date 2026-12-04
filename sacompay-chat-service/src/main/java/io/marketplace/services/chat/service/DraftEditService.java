package io.marketplace.services.chat.service;

import io.marketplace.services.chat.feature.topup.model.MobileTopupDraft;
import io.marketplace.services.chat.feature.topup.service.MobileTopupProcessor;
import io.marketplace.services.chat.feature.transfer.model.TransferDraftState;
import io.marketplace.services.chat.feature.transfer.service.TransferProcessor;
import io.marketplace.services.chat.model.ProcessedTurn;
import io.marketplace.services.chat.model.api.EditDraftRequest;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.repository.ChatRepository;
import io.marketplace.services.chat.utils.Json;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DraftEditService {
    private final ChatRepository repository;
    private final TransferProcessor transfers;
    private final MobileTopupProcessor topups;
    private final Json json;

    public SendResponse edit(
            String chat, String draft, String customerId, EditDraftRequest request) {
        LifecycleRequests.validate(request.getRequestId(), request.getVersion());
        String hash = LifecycleRequests.hash(json, "EDIT_DRAFT", chat, draft, request);
        var start =
                repository.startEdit(
                        chat,
                        customerId,
                        draft,
                        request.getRequestId(),
                        request.getVersion(),
                        hash,
                        request.getChanges());
        if (start.replay() != null) return start.replay();
        ProcessedTurn result =
                switch (start.draft()) {
                    case TransferDraftState transfer ->
                            transfers.edit(customerId, transfer, request.getChanges());
                    case MobileTopupDraft topup ->
                            topups.edit(customerId, topup, request.getChanges());
                    default -> throw new IllegalStateException("Unknown draft");
                };
        return repository.finish(chat, customerId, start, result);
    }
}
