package io.marketplace.services.chat.feature.topup;

import io.marketplace.services.chat.common.constant.DraftField;
import io.marketplace.services.chat.common.i18n.MessageService;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class TopupReplyComposer {
    private final MessageService messageService;

    public String question(List<String> missing) {
        if (missing.size() == 2
                && missing.contains(DraftField.PHONE_NUMBER)
                && missing.contains(DraftField.AMOUNT)) {
            return messageService.getMessage("topup.missing_phone_and_amount");
        }
        if (missing.size() == 1 && missing.contains(DraftField.AMOUNT)) {
            return messageService.getMessage("topup.missing_amount");
        }
        if (missing.contains(DraftField.PHONE_NUMBER)) {
            return messageService.getMessage("topup.ask_phone");
        }
        if (missing.contains(DraftField.PROVIDER_CODE)) {
            return messageService.getMessage("topup.unsupported_provider");
        }
        if (missing.contains(DraftField.AMOUNT)) {
            return messageService.getMessage("topup.ask_amount");
        }
        if (missing.contains(DraftField.SOURCE_ACCOUNT)) {
            return messageService.getMessage("topup.ask_source");
        }
        return messageService.getMessage("topup.review_draft");
    }
}
