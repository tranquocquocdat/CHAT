package io.marketplace.services.chat.service;

import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.model.ProcessedTurn;
import io.marketplace.services.chat.model.api.EditDraftRequest;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.model.topup.MobileTopupDraft;
import io.marketplace.services.chat.model.transfer.TransferDraftState;
import io.marketplace.services.chat.repository.ChatRepository;
import io.marketplace.services.chat.service.topup.MobileTopupProcessor;
import io.marketplace.services.chat.service.transfer.DraftActions;
import io.marketplace.services.chat.service.transfer.TransferProcessor;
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
    private final MessageService messages;

    public SendResponse edit(
            String chat, String draft, String customerId, EditDraftRequest request) {
        LifecycleRequests.validate(request.getRequestId(), request.getVersion());
        new DraftActions(messages).validateChanges(request.getChanges());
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
