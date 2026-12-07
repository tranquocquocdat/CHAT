package io.marketplace.services.chat.service.validation;

import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.model.api.DraftChanges;
import io.marketplace.services.chat.utils.PhoneNumbers;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.stream.Stream;

/** Draft action validation shared by turn persistence and task processing. */
@Component
@RequiredArgsConstructor
public final class DraftActions {
    private final MessageService messages;

    public void validateChanges(DraftChanges changes) {
        if (changes == null
                || Stream.of(
                                changes.getBankCode(),
                                changes.getAccountNo(),
                                changes.getAmount(),
                                changes.getReference(),
                                changes.getSourceAccountRef(),
                                changes.getPhoneNumber())
                        .allMatch(Objects::isNull))
            throw ApiException.bad(messages.getMessage("draft.invalid_changes"));
        if (Stream.of(changes.getBankCode(), changes.getSourceAccountRef())
                .anyMatch(value -> value != null && value.isBlank()))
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
}
