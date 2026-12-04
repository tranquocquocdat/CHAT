package io.marketplace.services.chat.client.ai.response.component;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import lombok.Builder;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@Builder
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
        return AiResponseCandidateFields.builder()
                .bank(null)
                .accountNo(null)
                .phoneNumber(null)
                .amount(null)
                .reference(null)
                .build();
    }

    @AssertTrue(message = "AI amount candidates must be positive")
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isAmountPositive() {
        return amount.stream()
                .allMatch(candidate -> candidate.value() == null || candidate.value() > 0);
    }
}
