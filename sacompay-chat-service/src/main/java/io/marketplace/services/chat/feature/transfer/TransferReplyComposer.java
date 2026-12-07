package io.marketplace.services.chat.feature.transfer;

import io.marketplace.services.chat.common.constant.DraftField;
import io.marketplace.services.chat.common.i18n.MessageService;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.util.List;

/** Composes localized missing-field questions and the ready-for-review message. */
@Component
@RequiredArgsConstructor
public class TransferReplyComposer {
    private final MessageService messages;

    public String question(List<String> missing, TransferDraftState draft) {
        if (TransferDraftState.missingAllTransferDetails(missing))
            return messages.getMessage("transfer.missing_all");
        if (missing.contains(DraftField.BANK)) return messages.getMessage("transfer.ask_bank");
        if (missing.contains(DraftField.ACCOUNT_NO))
            return messages.getMessage("transfer.ask_account");
        if (missing.contains(DraftField.BENEFICIARY_NAME))
            return messages.getMessage("transfer.ask_beneficiary_name");
        if (missing.contains(DraftField.AMOUNT))
            return messages.getMessage(
                    "transfer.amount_question",
                    new Object[] {draft.account(), draft.bank().name()});
        if (missing.contains(DraftField.SOURCE_ACCOUNT))
            return messages.getMessage("transfer.ask_source");
        return messages.getMessage("transfer.review_draft");
    }
}
