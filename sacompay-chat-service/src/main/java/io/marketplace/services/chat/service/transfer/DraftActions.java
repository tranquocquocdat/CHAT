package io.marketplace.services.chat.service.transfer;

import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.model.api.DraftChanges;
import io.marketplace.services.chat.utils.AccountIdentifier;
import io.marketplace.services.chat.utils.PhoneNumbers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Draft action validation shared by turn persistence and task processing. */
@Component
@RequiredArgsConstructor
public final class DraftActions {
    private final MessageService messages;

    public void validateChanges(DraftChanges changes) {
        if (changes == null
                || (changes.getBankCode() == null
                        && changes.getAccountNo() == null
                        && changes.getAmount() == null
                        && changes.getReference() == null
                        && changes.getSourceAccountRef() == null
                        && changes.getPhoneNumber() == null))
            throw ApiException.bad(messages.getMessage("draft.invalid_changes"));
        if (changes.getAmount() != null
                && (changes.getAmount() <= 0 || changes.getAmount() > 999999999999L))
            throw ApiException.bad(messages.getMessage("draft.invalid_amount"));
        validateText(changes.getBankCode(), 128, false);
        validateText(changes.getAccountNo(), 128, false);
        validateText(changes.getReference(), ChatProtocol.REFERENCE_LIMIT, true);
        validateText(changes.getSourceAccountRef(), 128, false);
        validateText(changes.getPhoneNumber(), 128, false);
        if (changes.getAccountNo() != null && !AccountIdentifier.valid(changes.getAccountNo()))
            throw ApiException.bad(messages.getMessage("draft.invalid_edit_data"));
        if (changes.getPhoneNumber() != null
                && PhoneNumbers.normalize(changes.getPhoneNumber()) == null)
            throw ApiException.bad(messages.getMessage("draft.invalid_phone"));
    }

    public void validateChanges(DraftChanges changes, TaskType task) {
        validateChanges(changes);
        if (task == TaskType.TOPUP
                ? changes.getBankCode() != null
                        || changes.getAccountNo() != null
                        || changes.getReference() != null
                : changes.getPhoneNumber() != null)
            throw ApiException.bad(messages.getMessage("draft.field_mismatch"));
    }

    private void validateText(String value, int max, boolean blankAllowed) {
        if (value != null && (value.length() > max || !blankAllowed && value.isBlank()))
            throw ApiException.bad(messages.getMessage("draft.invalid_edit_data"));
    }
}
