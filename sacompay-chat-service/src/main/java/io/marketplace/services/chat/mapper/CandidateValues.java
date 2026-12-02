package io.marketplace.services.chat.mapper;

import io.marketplace.services.chat.model.ai.UnderstandResponse.Candidate;
import io.marketplace.services.chat.service.client.banking.BankingData;
import io.marketplace.services.chat.utils.PhoneNumbers;
import java.util.*;

/** Use typed upstream values; distinct alternatives still require customer clarification. */
public final class CandidateValues {
    private CandidateValues() {}

    private static <T> T one(List<Candidate<T>> candidates) {
        var values =
                candidates.stream()
                        .map(Candidate::value)
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList();
        return values.size() == 1 ? values.getFirst() : null;
    }

    public static String bank(List<Candidate<String>> candidates, BankingData banking) {
        var value = one(candidates);
        return value == null ? null : banking.bankCode(value);
    }

    public static String account(List<Candidate<String>> candidates) {
        var value = one(candidates);
        return value == null ? null : value.replaceAll("[\\s-]", "");
    }

    public static Long amount(List<Candidate<Long>> candidates) {
        return one(candidates);
    }

    public static String phone(List<Candidate<String>> candidates) {
        return PhoneNumbers.normalize(one(candidates));
    }

    public static String reference(List<Candidate<String>> candidates) {
        return one(candidates);
    }
}
