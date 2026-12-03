package io.marketplace.services.chat.model.ai.response.component;

import jakarta.validation.constraints.*;
import jakarta.validation.Valid;

import java.util.List;
import tools.jackson.databind.annotation.JsonNaming;
import tools.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record AiResponseCandidateFields(
        List<@NotNull @Valid AiResponseCandidate<String>> bank,
        List<@NotNull @Valid AiResponseCandidate<String>> accountNo,
        List<@NotNull @Valid AiResponseCandidate<String>> phoneNumber,
        List<@NotNull @Valid AiResponseCandidate<Long>> amount,
        List<@NotNull @Valid AiResponseCandidate<String>> reference) {
    public AiResponseCandidateFields {
        bank = copy(bank);
        accountNo = copy(accountNo);
        phoneNumber = copy(phoneNumber);
        amount = copy(amount);
        reference = copy(reference);
    }

    private static <T> List<AiResponseCandidate<T>> copy(List<AiResponseCandidate<T>> value) {
        return value == null ? List.of() : List.copyOf(value);
    }

    public static AiResponseCandidateFields empty() {
        return new AiResponseCandidateFields(null, null, null, null, null);
    }

    @AssertTrue(message = "AI amount candidates must be positive")
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isAmountPositive() {
        return amount.stream()
                .allMatch(candidate -> candidate.value() == null || candidate.value() > 0);
    }
}
