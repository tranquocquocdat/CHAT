package io.marketplace.services.chat.client.transaction.response.component;

import io.marketplace.services.chat.model.api.DraftView;
import io.marketplace.services.chat.model.api.TopupDraft;
import io.marketplace.services.chat.model.api.TransferDraft;

import lombok.Builder;

/** Correlation and financial values supplied by the execution service, without UI fields. */
@Builder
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
            return TransactionDetails.builder()
                    .draftId(d.getDraftId())
                    .executedVersion(d.getVersion())
                    .taskType(d.getTaskType())
                    .sourceAccountRef(
                            d.getSourceAccount() == null ? null : d.getSourceAccount().getRef())
                    .amount(d.getAmount())
                    .bankCode(d.getTargetBank() == null ? null : d.getTargetBank().getCode())
                    .accountNo(d.getTargetAccount())
                    .reference(d.getTransferContent())
                    .build();
        var d = (TopupDraft) snapshot;
        return TransactionDetails.builder()
                .draftId(d.getDraftId())
                .executedVersion(d.getVersion())
                .taskType(d.getTaskType())
                .sourceAccountRef(
                        d.getSourceAccount() == null ? null : d.getSourceAccount().getRef())
                .amount(d.getAmount())
                .phoneNumber(d.getPhoneNumber())
                .providerCode(d.getProviderCode())
                .fee(d.getFee())
                .totalAmount(d.getTotalAmount())
                .build();
    }
}
