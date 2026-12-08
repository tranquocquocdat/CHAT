package io.marketplace.services.chat.feature.transfer;

import io.marketplace.services.chat.common.constant.DraftField;
import io.marketplace.services.chat.common.i18n.MessageService;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class TransferReplyComposer {
    private final MessageService messageService;

    public String question(List<String> missing, TransferDraftState draft) {
        if (TransferDraftState.missingAllTransferDetails(missing)) {
            return messageService.getMessage("transfer.missing_all");
        }
        if (missing.contains(DraftField.BANK)) {
            return messageService.getMessage("transfer.ask_bank");
        }
        if (missing.contains(DraftField.ACCOUNT_NO)) {
            return messageService.getMessage("transfer.ask_account");
        }
        if (missing.contains(DraftField.BENEFICIARY_NAME)) {
            return messageService.getMessage("transfer.ask_beneficiary_name");
        }
        if (missing.contains(DraftField.AMOUNT)) {
            return messageService.getMessage(
                    "transfer.amount_question",
                    new Object[] {draft.account(), draft.bank().name()});
        }
        if (missing.contains(DraftField.SOURCE_ACCOUNT)) {
            return messageService.getMessage("transfer.ask_source");
        }
        return messageService.getMessage("transfer.review_draft");
    }
}
