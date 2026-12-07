package io.marketplace.services.chat.feature.topup;

import io.marketplace.services.chat.common.constant.DraftField;
import io.marketplace.services.chat.common.i18n.MessageService;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.util.List;

/** Composes localized missing-field questions and the ready-for-review message. */
@Component
@RequiredArgsConstructor
public class TopupReplyComposer {
    private final MessageService messages;

    public String question(List<String> missing) {
        if (missing.size() == 2
                && missing.contains(DraftField.PHONE_NUMBER)
                && missing.contains(DraftField.AMOUNT))
            return messages.getMessage("topup.missing_phone_and_amount");
        if (missing.size() == 1 && missing.contains(DraftField.AMOUNT))
            return messages.getMessage("topup.missing_amount");
        if (missing.contains(DraftField.PHONE_NUMBER))
            return messages.getMessage("topup.ask_phone");
        if (missing.contains(DraftField.PROVIDER_CODE))
            return messages.getMessage("topup.unsupported_provider");
        if (missing.contains(DraftField.AMOUNT)) return messages.getMessage("topup.ask_amount");
        if (missing.contains(DraftField.SOURCE_ACCOUNT))
            return messages.getMessage("topup.ask_source");
        return messages.getMessage("topup.review_draft");
    }
}
