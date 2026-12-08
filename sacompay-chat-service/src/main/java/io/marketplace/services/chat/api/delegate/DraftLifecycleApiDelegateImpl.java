package io.marketplace.services.chat.api.delegate;

import io.marketplace.services.chat.api.DraftLifecycleApiDelegate;
import io.marketplace.services.chat.model.api.EditDraftRequest;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.model.api.UpdateDraftResultRequest;
import io.marketplace.services.chat.service.DraftEditService;
import io.marketplace.services.chat.service.TransactionResultService;
import io.marketplace.services.chat.utils.ContextUtils;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DraftLifecycleApiDelegateImpl implements DraftLifecycleApiDelegate {
    private final DraftEditService draftEditService;
    private final TransactionResultService transactionResultService;

    @Override
    public ResponseEntity<SendResponse> editDraft(
            String chatId, String draftId, EditDraftRequest body) {
        return ResponseEntity.ok(
                draftEditService.edit(chatId, draftId, ContextUtils.customerId(), body));
    }

    @Override
    public ResponseEntity<SendResponse> updateDraftResult(
            String chatId, String draftId, UpdateDraftResultRequest body) {
        return ResponseEntity.ok(
                transactionResultService.sync(chatId, draftId, ContextUtils.customerId(), body));
    }
}
