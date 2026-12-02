package vn.sacompay.chat.application;

import vn.sacompay.chat.generated.model.SendResponse;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import vn.sacompay.chat.generated.model.EditDraftRequest;
import vn.sacompay.chat.api.request.*;
import vn.sacompay.chat.persistence.ChatRepository;
import vn.sacompay.chat.support.Json;
import vn.sacompay.chat.transfer.*;
import vn.sacompay.chat.topup.*;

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
        DraftActions.validateChanges(request.getChanges());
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
                    case TransferDraft transfer ->
                            transfers.edit(customerId, transfer, request.getChanges());
                    case MobileTopupDraft topup ->
                            topups.edit(customerId, topup, request.getChanges());
                    default -> throw new IllegalStateException("Unknown draft");
                };
        return repository.finish(chat, customerId, start, result);
    }
}
