package io.marketplace.services.chat.feature.transfer;

import io.marketplace.services.chat.common.constant.DraftField;
import io.marketplace.services.chat.model.banking.BankInfo;
import io.marketplace.services.chat.model.banking.FundingAccount;

import lombok.Builder;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * Business form for transfer.domestic, built from the verified, merged draft. Source account and
 * official beneficiary name come from banking data, not AI. Missing fields follow the question
 * priority; balance and limits are checked separately.
 */
@Builder
public record TransferForm(
        FundingAccount sourceAccount,
        BankInfo targetBank,
        String targetAccount,
        String beneficiaryName,
        Long amount,
        String transferContent) {
    public static TransferForm from(TransferDraftState draft) {
        return TransferForm.builder()
                .sourceAccount(draft.sourceAccount())
                .targetBank(draft.bank())
                .targetAccount(draft.account())
                .beneficiaryName(draft.beneficiaryName())
                .amount(draft.amount())
                .transferContent(draft.reference())
                .build();
    }

    public boolean lookupFailed() {
        return targetBank != null && targetAccount != null && beneficiaryName == null;
    }

    public static boolean missingAllTransferDetails(List<String> missing) {
        return new HashSet<>(missing)
                .containsAll(List.of(DraftField.AMOUNT, DraftField.ACCOUNT_NO, DraftField.BANK));
    }

    public List<String> missingFields() {
        List<String> missing = new ArrayList<>();
        if (targetBank == null) missing.add(DraftField.BANK);
        if (targetAccount == null) missing.add(DraftField.ACCOUNT_NO);
        if (lookupFailed()) missing.add(DraftField.BENEFICIARY_NAME);
        if (amount == null || amount <= 0) missing.add(DraftField.AMOUNT);
        if (sourceAccount == null || sourceAccount.ref() == null || sourceAccount.display() == null)
            missing.add(DraftField.SOURCE_ACCOUNT);
        return List.copyOf(missing);
    }
}
