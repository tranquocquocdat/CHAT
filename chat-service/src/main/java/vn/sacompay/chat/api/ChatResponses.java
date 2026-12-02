package vn.sacompay.chat.api;

import java.util.List;
import vn.sacompay.chat.generated.model.*;
import vn.sacompay.chat.model.TaskDraft;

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
        if (value instanceof vn.sacompay.chat.transfer.TransferDraft d) {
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
        var d = (vn.sacompay.chat.topup.MobileTopupDraft) value;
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

    public static SourceAccount source(vn.sacompay.chat.model.SourceAccount source) {
        return source == null ? null : new SourceAccount(source.ref(), source.display());
    }

    public static Bank bank(vn.sacompay.chat.model.Bank bank) {
        return bank == null ? null : new Bank(bank.code(), bank.name());
    }

    public static vn.sacompay.chat.model.SourceAccount storedSource(SourceAccount source) {
        return source == null
                ? null
                : new vn.sacompay.chat.model.SourceAccount(source.getRef(), source.getDisplay());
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
}
