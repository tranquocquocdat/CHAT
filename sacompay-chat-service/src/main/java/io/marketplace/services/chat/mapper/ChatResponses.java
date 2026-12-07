package io.marketplace.services.chat.mapper;

import io.marketplace.services.chat.client.transaction.response.VerifiedTransactionResult;
import io.marketplace.services.chat.feature.topup.TopupDraftState;
import io.marketplace.services.chat.feature.transfer.TransferDraftState;
import io.marketplace.services.chat.model.TaskDraft;
import io.marketplace.services.chat.model.api.Attachment;
import io.marketplace.services.chat.model.api.Bank;
import io.marketplace.services.chat.model.api.BeneficiaryOption;
import io.marketplace.services.chat.model.api.ChatMessage;
import io.marketplace.services.chat.model.api.DraftView;
import io.marketplace.services.chat.model.api.SourceAccount;
import io.marketplace.services.chat.model.api.TopupDraft;
import io.marketplace.services.chat.model.api.TransactionReceipt;
import io.marketplace.services.chat.model.api.TransferDraft;
import io.marketplace.services.chat.model.banking.BankInfo;
import io.marketplace.services.chat.model.banking.FundingAccount;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

/** Assemble the OpenAPI response directly from verified business data. */
public final class ChatResponses {
    private ChatResponses() {}

    public static ChatMessage message(
            String id,
            ChatMessage.RoleEnum role,
            String createdAt,
            String text,
            Attachment attachment,
            DraftView draft,
            TransactionReceipt transaction) {
        return new ChatMessage(id, role, createdAt, draft)
                .text(text)
                .attachment(attachment)
                .transaction(transaction);
    }

    public static DraftView draft(TaskDraft value) {
        if (value instanceof TransferDraftState d) {
            return new TransferDraft(
                            d.draftId(),
                            d.version(),
                            d.status(),
                            d.taskType().code(),
                            List.copyOf(d.progress().missingFields()))
                    .sourceAccount(source(d.sourceAccount()))
                    .targetBank(bank(d.bank()))
                    .targetAccount(d.account())
                    .beneficiaryName(d.beneficiaryName())
                    .amount(d.amount())
                    .transferContent(d.reference())
                    .beneficiaryOptions(
                            d.beneficiaryOptions() == null
                                    ? List.of()
                                    : d.beneficiaryOptions().stream()
                                            .map(
                                                    b ->
                                                            new BeneficiaryOption(
                                                                    b.displayName(),
                                                                    b.bankCode(),
                                                                    b.bankName(),
                                                                    b.accountNo()))
                                            .toList());
        }
        var d = (TopupDraftState) value;
        List<Long> options = d.amountOptions() == null ? List.of() : List.copyOf(d.amountOptions());
        Long defaultAmount =
                d.defaultAmount() != null && options.contains(d.defaultAmount())
                        ? d.defaultAmount()
                        : null;
        return new TopupDraft(
                        d.draftId(),
                        d.version(),
                        d.status(),
                        d.taskType().code(),
                        d.fee(),
                        List.copyOf(d.progress().missingFields()))
                .phoneNumber(d.phoneNumber())
                .providerCode(d.providerCode())
                .providerName(d.providerName())
                .amount(d.amount())
                .sourceAccount(source(d.sourceAccount()))
                .totalAmount(d.totalAmount())
                .amountOptions(options)
                .defaultAmount(defaultAmount);
    }

    public static TaskDraft fromSnapshot(DraftView view) {
        if (view instanceof TransferDraft d)
            return TransferDraftState.builder()
                    .draftId(d.getDraftId())
                    .version(d.getVersion())
                    .status(d.getStatus())
                    .sourceAccount(storedSource(d.getSourceAccount()))
                    .bank(
                            d.getTargetBank() == null
                                    ? null
                                    : new BankInfo(
                                            d.getTargetBank().getCode(),
                                            d.getTargetBank().getName()))
                    .account(d.getTargetAccount())
                    .beneficiaryName(d.getBeneficiaryName())
                    .amount(d.getAmount())
                    .reference(d.getTransferContent())
                    .build();
        var d = (TopupDraft) view;
        return TopupDraftState.builder()
                .draftId(d.getDraftId())
                .version(d.getVersion())
                .status(d.getStatus())
                .sourceAccount(storedSource(d.getSourceAccount()))
                .phoneNumber(d.getPhoneNumber())
                .providerCode(d.getProviderCode())
                .providerName(d.getProviderName())
                .amount(d.getAmount())
                .fee(d.getFee())
                .totalAmount(d.getTotalAmount())
                .build();
    }

    public static TransactionReceipt transaction(
            DraftView approved, VerifiedTransactionResult result) {
        Long amount =
                approved instanceof TransferDraft transfer
                        ? transfer.getAmount()
                        : ((TopupDraft) approved).getAmount();
        return new TransactionReceipt(
                draftId(approved),
                version(approved),
                TransactionReceipt.TaskTypeEnum.fromValue(approved.getTaskType()),
                result.transactionId(),
                TransactionReceipt.StatusEnum.fromValue(result.status()),
                amount,
                result.completedAt() == null
                        ? null
                        : OffsetDateTime.parse(result.completedAt())
                                .withOffsetSameInstant(ZoneOffset.UTC));
    }

    public static SourceAccount source(FundingAccount source) {
        return source == null ? null : new SourceAccount(source.ref(), source.display());
    }

    public static Bank bank(BankInfo bank) {
        return bank == null ? null : new Bank(bank.code(), bank.name());
    }

    public static FundingAccount storedSource(SourceAccount source) {
        return source == null ? null : new FundingAccount(source.getRef(), source.getDisplay());
    }

    public static String draftId(DraftView draft) {
        return draft instanceof TransferDraft d
                ? d.getDraftId()
                : ((TopupDraft) draft).getDraftId();
    }

    public static int version(DraftView draft) {
        return draft instanceof TransferDraft d
                ? d.getVersion()
                : ((TopupDraft) draft).getVersion();
    }

    public static String status(DraftView draft) {
        return draft instanceof TransferDraft d ? d.getStatus() : ((TopupDraft) draft).getStatus();
    }
}
