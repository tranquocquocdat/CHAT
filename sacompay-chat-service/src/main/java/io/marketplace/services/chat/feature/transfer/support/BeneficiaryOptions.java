package io.marketplace.services.chat.feature.transfer.support;

import io.marketplace.services.chat.client.banking.BankingData;
import io.marketplace.services.chat.client.banking.response.Beneficiary;
import io.marketplace.services.chat.client.banking.response.Recipient;
import io.marketplace.services.chat.feature.transfer.TransferDraftState;
import io.marketplace.services.chat.model.api.BeneficiaryOption;
import io.marketplace.services.chat.utils.AccountIdentifier;
import io.marketplace.services.chat.utils.TextValues;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

public final class BeneficiaryOptions {
    private static final int MAX_OPTIONS = 10;

    private BeneficiaryOptions() {}

    public static boolean needsOptions(TransferDraftState draft) {
        return (draft.bank() == null || draft.account() == null)
                && (draft.bank() != null || draft.account() != null || draft.amount() != null);
    }

    public static List<BeneficiaryOption> forDraft(
            BankingData banking,
            List<Beneficiary> saved,
            TransferDraftState draft,
            List<Recipient> matching) {
        if (draft.bank() != null && draft.account() != null) {
            return List.of();
        }
        if (matching.isEmpty() && !needsOptions(draft)) {
            return List.of();
        }
        List<Beneficiary> candidates =
                matching.isEmpty()
                        ? saved
                        : matching.stream()
                                .map(recipient -> new Beneficiary(recipient.name(), recipient))
                                .toList();
        ArrayList<BeneficiaryOption> options = new ArrayList<BeneficiaryOption>();
        for (Beneficiary candidate : candidates) {
            Recipient recipient = candidate.recipient();
            String code = banking.bankCode(recipient.bank());
            if (code == null || !AccountIdentifier.valid(recipient.account())) {
                continue;
            }
            if (draft.bank() != null && !code.equals(draft.bankCode())) {
                continue;
            }
            if (draft.account() != null && !draft.account().equals(recipient.account())) {
                continue;
            }
            if (options.stream()
                    .anyMatch(
                            option ->
                                    option.getBankCode().equals(code)
                                            && option.getAccountNo().equals(recipient.account()))) {
                continue;
            }
            String label = Objects.toString(candidate.alias(), "").strip();
            if (label.isEmpty()) {
                label = Objects.toString(recipient.name(), recipient.account());
            }
            options.add(
                    new BeneficiaryOption(
                            label,
                            code,
                            Objects.toString(banking.bankName(code), code),
                            recipient.account()));
            if (options.size() == MAX_OPTIONS) {
                break;
            }
        }
        return List.copyOf(options);
    }

    public static List<BeneficiaryOption> copy(List<BeneficiaryOption> options) {
        return options == null
                ? List.of()
                : options.stream()
                        .map(
                                option ->
                                        new BeneficiaryOption(
                                                option.getDisplayName(),
                                                option.getBankCode(),
                                                option.getBankName(),
                                                option.getAccountNo()))
                        .toList();
    }

    public static List<Recipient> matchingRecipients(List<Beneficiary> saved, String text) {
        return saved.stream()
                .filter(
                        s ->
                                aliasMatches(text, s.alias())
                                        || officialNameMatches(text, s.recipient().name()))
                .map(Beneficiary::recipient)
                .distinct()
                .toList();
    }

    public static boolean aliasMatches(String text, String alias) {

        String input = Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        for (String spelling :
                List.of(alias.toLowerCase(Locale.ROOT), TextValues.normalize(alias))) {
            if (Pattern.compile(
                            "(?<![\\p{L}\\p{N}])" + Pattern.quote(spelling) + "(?![\\p{L}\\p{N}])")
                    .matcher(input)
                    .find()) {
                return true;
            }
        }
        return false;
    }

    private static boolean officialNameMatches(String text, String name) {
        String normalized = TextValues.normalize(name);
        if (normalized.isBlank()) {
            return false;
        }
        return Pattern.compile(
                        "(?<![\\p{L}\\p{N}])" + Pattern.quote(normalized) + "(?![\\p{L}\\p{N}])")
                .matcher(TextValues.normalize(text))
                .find();
    }
}
