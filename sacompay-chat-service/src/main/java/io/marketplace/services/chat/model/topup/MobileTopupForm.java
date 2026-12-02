package io.marketplace.services.chat.model.topup;

import io.marketplace.services.chat.common.constant.DraftField;
import io.marketplace.services.chat.model.FundingAccount;
import java.util.ArrayList;
import java.util.List;

/**
 * Business form for mobile.topup after phone/provider/source/catalog resolution. Only phoneNumber
 * and amount can originate from AI; fee/total and provider are derived by Chat. Completeness does
 * not replace the processor's balance and limit checks.
 */
public record MobileTopupForm(
        FundingAccount sourceAccount,
        String phoneNumber,
        String providerCode,
        String providerName,
        Long amount,
        long fee,
        Long totalAmount) {
    public static MobileTopupForm from(MobileTopupDraft draft) {
        return new MobileTopupForm(
                draft.sourceAccount(),
                draft.phoneNumber(),
                draft.providerCode(),
                draft.providerName(),
                draft.amount(),
                draft.fee(),
                draft.totalAmount());
    }

    public List<String> missingFields() {
        List<String> missing = new ArrayList<>();
        if (phoneNumber == null) missing.add(DraftField.PHONE_NUMBER);
        else if (providerCode == null) missing.add(DraftField.PROVIDER_CODE);
        if (amount == null) missing.add(DraftField.AMOUNT);
        if (sourceAccount == null) missing.add(DraftField.SOURCE_ACCOUNT);
        return List.copyOf(missing);
    }
}
