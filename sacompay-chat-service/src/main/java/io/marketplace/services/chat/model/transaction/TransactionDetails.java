package io.marketplace.services.chat.model.transaction;

import io.marketplace.services.chat.model.api.DraftView;
import io.marketplace.services.chat.model.api.TopupDraft;
import io.marketplace.services.chat.model.api.TransferDraft;

/** Correlation and financial values supplied by the execution service, without UI fields. */
public record TransactionDetails(
        String draftId,
        int executedVersion,
        String taskType,
        String sourceAccountRef,
        Long amount,
        String bankCode,
        String accountNo,
        String reference,
        String phoneNumber,
        String providerCode,
        Long fee,
        Long totalAmount) {
    public static TransactionDetails from(DraftView snapshot) {
        if (snapshot instanceof TransferDraft d)
            return new TransactionDetails(
                    d.getDraftId(),
                    d.getVersion(),
                    d.getTaskType(),
                    d.getSourceAccount() == null ? null : d.getSourceAccount().getRef(),
                    d.getAmount(),
                    d.getTargetBank() == null ? null : d.getTargetBank().getCode(),
                    d.getTargetAccount(),
                    d.getTransferContent(),
                    null,
                    null,
                    null,
                    null);
        var d = (TopupDraft) snapshot;
        return new TransactionDetails(
                d.getDraftId(),
                d.getVersion(),
                d.getTaskType(),
                d.getSourceAccount() == null ? null : d.getSourceAccount().getRef(),
                d.getAmount(),
                null,
                null,
                null,
                d.getPhoneNumber(),
                d.getProviderCode(),
                d.getFee(),
                d.getTotalAmount());
    }
}
