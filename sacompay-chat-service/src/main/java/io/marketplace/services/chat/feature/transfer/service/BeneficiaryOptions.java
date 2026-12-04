package io.marketplace.services.chat.feature.transfer.service;

import io.marketplace.services.chat.client.banking.BankingData;
import io.marketplace.services.chat.feature.transfer.model.TransferDraftState;
import io.marketplace.services.chat.model.BeneficiaryChoice;
import io.marketplace.services.chat.model.banking.Beneficiary;
import io.marketplace.services.chat.model.banking.Recipient;
import io.marketplace.services.chat.utils.AccountIdentifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Small contextual choices; selecting one still goes through ordinary draft validation. */
public final class BeneficiaryOptions {
    private static final int MAX_OPTIONS = 10;

    private BeneficiaryOptions() {}

    public static List<BeneficiaryChoice> forDraft(
            BankingData banking,
            String customerId,
            TransferDraftState draft,
            List<Recipient> matching) {
        if (draft.bank() != null && draft.account() != null) return List.of();
        if (matching.isEmpty()
                && draft.bank() == null
                && draft.account() == null
                && draft.amount() == null) return List.of();
        List<Beneficiary> candidates =
                matching.isEmpty()
                        ? banking.beneficiaries(customerId)
                        : matching.stream()
                                .map(recipient -> new Beneficiary(recipient.name(), recipient))
                                .toList();
        var options = new ArrayList<BeneficiaryChoice>();
        for (var saved : candidates) {
            var recipient = saved.recipient();
            String code = banking.bankCode(recipient.bank());
            if (code == null || !AccountIdentifier.valid(recipient.account())) continue;
            if (draft.bank() != null && !code.equals(draft.bankCode())) continue;
            if (draft.account() != null && !draft.account().equals(recipient.account())) continue;
            if (options.stream()
                    .anyMatch(
                            option ->
                                    option.bankCode().equals(code)
                                            && option.accountNo().equals(recipient.account())))
                continue;
            String label = Objects.toString(saved.alias(), "").strip();
            if (label.isEmpty()) label = Objects.toString(recipient.name(), recipient.account());
            options.add(
                    BeneficiaryChoice.builder()
                            .displayName(label)
                            .bankCode(code)
                            .bankName(Objects.toString(banking.bankName(code), code))
                            .accountNo(recipient.account())
                            .build());
            if (options.size() == MAX_OPTIONS) break;
        }
        return List.copyOf(options);
    }
}
