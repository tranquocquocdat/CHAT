package io.marketplace.services.chat.service.validation;

import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.model.api.DraftChanges;
import io.marketplace.services.chat.utils.PhoneNumbers;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public final class DraftActions {
    private final MessageService messageService;

    public void validateChanges(DraftChanges changes) {
        if (changes == null
                || (changes.getBankCode() == null
                        && changes.getAccountNo() == null
                        && changes.getAmount() == null
                        && changes.getReference() == null
                        && changes.getSourceAccountRef() == null
                        && changes.getPhoneNumber() == null)) {
            throw ApiException.bad(messageService.getMessage("draft.invalid_changes"));
        }
        if ((changes.getBankCode() != null && changes.getBankCode().isBlank())
                || (changes.getSourceAccountRef() != null
                        && changes.getSourceAccountRef().isBlank())) {
            throw ApiException.bad(messageService.getMessage("draft.invalid_edit_data"));
        }
        if (changes.getPhoneNumber() != null
                && PhoneNumbers.normalize(changes.getPhoneNumber()) == null) {
            throw ApiException.bad(messageService.getMessage("draft.invalid_phone"));
        }
    }

    public void validateChanges(DraftChanges changes, TaskType task) {
        validateChanges(changes);
        boolean invalidFields =
                task == TaskType.TOPUP
                        ? changes.getBankCode() != null
                                || changes.getAccountNo() != null
                                || changes.getReference() != null
                        : changes.getPhoneNumber() != null;
        if (invalidFields) {
            throw ApiException.bad(messageService.getMessage("draft.field_mismatch"));
        }
    }
}
