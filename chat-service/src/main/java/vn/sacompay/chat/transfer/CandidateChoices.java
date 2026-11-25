package vn.sacompay.chat.transfer;

import com.fasterxml.jackson.annotation.*;

import vn.sacompay.chat.support.DraftField;

import java.util.List;

/** Verified alternatives survive when another field temporarily needs selection. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CandidateChoices(
        @JsonProperty(DraftField.BANK) List<String> banks,
        @JsonProperty(DraftField.ACCOUNT_NO) List<String> accounts,
        List<String> amount) {
    public CandidateChoices {
        banks = banks == null ? List.of() : List.copyOf(banks);
        accounts = accounts == null ? List.of() : List.copyOf(accounts);
        amount = amount == null ? List.of() : List.copyOf(amount);
    }

    public static CandidateChoices empty() {
        return new CandidateChoices(null, null, null);
    }

    public List<String> values(String field) {
        return switch (field) {
            case DraftField.BANK -> banks;
            case DraftField.ACCOUNT_NO -> accounts;
            case DraftField.AMOUNT -> amount;
            default -> List.of();
        };
    }

    public CandidateChoices with(String field, List<String> values) {
        var choices = values.size() > 1 ? values : List.<String>of();
        return new CandidateChoices(
                DraftField.BANK.equals(field) ? choices : banks,
                DraftField.ACCOUNT_NO.equals(field) ? choices : accounts,
                DraftField.AMOUNT.equals(field) ? choices : amount);
    }
}
