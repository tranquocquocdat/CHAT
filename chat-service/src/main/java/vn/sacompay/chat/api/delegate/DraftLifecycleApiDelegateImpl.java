package vn.sacompay.chat.api.delegate;

import vn.sacompay.chat.security.CurrentCustomer;

import vn.sacompay.chat.generated.model.SendResponse;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import vn.sacompay.chat.application.*;
import vn.sacompay.chat.generated.api.DraftLifecycleApiDelegate;
import vn.sacompay.chat.generated.model.*;
import vn.sacompay.chat.support.*;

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
