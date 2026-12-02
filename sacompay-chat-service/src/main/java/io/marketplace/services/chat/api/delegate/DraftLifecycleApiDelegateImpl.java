package io.marketplace.services.chat.api.delegate;

import io.marketplace.services.chat.api.DraftLifecycleApiDelegate;
import io.marketplace.services.chat.common.security.CurrentCustomer;
import io.marketplace.services.chat.model.api.EditDraftRequest;
import io.marketplace.services.chat.model.api.SendResponse;
import io.marketplace.services.chat.model.api.UpdateDraftResultRequest;
import io.marketplace.services.chat.service.DraftEditService;
import io.marketplace.services.chat.service.TransactionResultService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DraftLifecycleApiDelegateImpl implements DraftLifecycleApiDelegate {
    private final DraftEditService edits;
    private final TransactionResultService results;
    private final HttpServletRequest request;

    @Override
    public ResponseEntity<SendResponse> editDraft(
            String chatId, String draftId, EditDraftRequest body) {
        return ResponseEntity.ok(edits.edit(chatId, draftId, customerId(), body));
    }

    @Override
    public ResponseEntity<SendResponse> updateDraftResult(
            String chatId, String draftId, UpdateDraftResultRequest body) {
        return ResponseEntity.ok(results.sync(chatId, draftId, customerId(), body));
    }

    private String customerId() {
        return CurrentCustomer.customerId(request);
    }
}
