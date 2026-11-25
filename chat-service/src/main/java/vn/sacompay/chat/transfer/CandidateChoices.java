package vn.sacompay.chat.transfer;

import com.fasterxml.jackson.annotation.*;

import java.util.List;

/** Verified alternatives survive when another field temporarily needs selection. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CandidateChoices(
        @JsonProperty("bank") List<String> banks,
        @JsonProperty("account_no") List<String> accounts,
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
            case "bank" -> banks;
            case "account_no" -> accounts;
            case "amount" -> amount;
            default -> List.of();
        };
    }

    public CandidateChoices with(String field, List<String> values) {
        var choices = values.size() > 1 ? values : List.<String>of();
        return new CandidateChoices(
                "bank".equals(field) ? choices : banks,
                "account_no".equals(field) ? choices : accounts,
                "amount".equals(field) ? choices : amount);
    }
}
