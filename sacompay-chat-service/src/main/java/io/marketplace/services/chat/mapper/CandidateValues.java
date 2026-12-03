package io.marketplace.services.chat.mapper;

import io.marketplace.services.chat.model.ai.response.component.AiResponseCandidate;
import io.marketplace.services.chat.service.client.banking.BankingData;
import io.marketplace.services.chat.utils.PhoneNumbers;
import java.util.*;

/** Use typed upstream values; distinct alternatives still require customer clarification. */
public final class CandidateValues {
    private CandidateValues() {}

    private static <T> T one(List<AiResponseCandidate<T>> candidates) {
        var values =
                candidates.stream()
                        .map(AiResponseCandidate::value)
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList();
        return values.size() == 1 ? values.getFirst() : null;
    }

    public static String bank(List<AiResponseCandidate<String>> candidates, BankingData banking) {
        var value = one(candidates);
        return value == null ? null : banking.bankCode(value);
    }

    public static String account(List<AiResponseCandidate<String>> candidates) {
        var value = one(candidates);
        return value == null ? null : value.replaceAll("[\\s-]", "");
    }

    public static Long amount(List<AiResponseCandidate<Long>> candidates) {
        return one(candidates);
    }

    public static String phone(List<AiResponseCandidate<String>> candidates) {
        return PhoneNumbers.normalize(one(candidates));
    }

    public static String reference(List<AiResponseCandidate<String>> candidates) {
        return one(candidates);
    }
}
