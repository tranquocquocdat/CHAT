package vn.sacompay.chat.ai;

import vn.sacompay.chat.ai.dto.UnderstandResponse;
import vn.sacompay.chat.ai.dto.UnderstandResponse.Candidate;
import vn.sacompay.chat.banking.BankingData;
import vn.sacompay.chat.support.TextValues;
import vn.sacompay.chat.support.AccountIdentifier;
import vn.sacompay.chat.topup.PhoneNumbers;
import vn.sacompay.chat.transfer.AmountParser;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Accept one distinct evidenced value. Ambiguous/invalid input stays missing; no option workflow.
 */
public final class CandidateValues {
    private CandidateValues() {}

    private static String source(Candidate<?> candidate, String text, UnderstandResponse ai) {
        if (AiContract.SOURCE_TEXT.equals(candidate.from())) return Objects.toString(text, "");
        if (AiContract.SOURCE_IMAGE.equals(candidate.from())
                && AiContract.IMAGE_OK.equals(ai.imageStatus())) return ai.imageDescription();
        return "";
    }

    private static <T, R> R one(
            List<Candidate<T>> candidates,
            String text,
            UnderstandResponse ai,
            Function<Candidate<T>, R> convert) {
        Set<R> values = new LinkedHashSet<>();
        for (var c : candidates) {
            if (c == null
                    || c.value() == null
                    || c.evidence() == null
                    || c.evidence().isBlank()
                    || !source(c, text, ai).contains(c.evidence())) continue;
            R value = convert.apply(c);
            if (value != null) values.add(value);
        }
        return values.size() == 1 ? values.iterator().next() : null;
    }

    public static String bank(
            List<Candidate<String>> candidates,
            String text,
            UnderstandResponse ai,
            BankingData banking) {
        return one(
                candidates,
                text,
                ai,
                c -> {
                    String code = banking.bankCode(c.value());
                    if (code == null) return null;
                    return code.equals(banking.bankCode(c.evidence()))
                                    || TextValues.normalize(c.evidence())
                                            .contains(TextValues.normalize(c.value()))
                            ? code
                            : null;
                });
    }

    public static String account(
            List<Candidate<String>> candidates, String text, UnderstandResponse ai) {
        return one(
                candidates,
                text,
                ai,
                c -> {
                    String value = c.value().replaceAll("[\\s-]", "");
                    return AccountIdentifier.valid(value)
                                    && containsAccount(c.evidence(), value)
                                    && containsAccount(source(c, text, ai), value)
                            ? value
                            : null;
                });
    }

    private static boolean containsAccount(String source, String account) {
        String grouped =
                Arrays.stream(account.split(""))
                        .map(Pattern::quote)
                        .collect(Collectors.joining("[\\s-]*"));
        return Pattern.compile("(?<![\\p{L}\\p{N}])" + grouped + "(?![\\p{L}\\p{N}])")
                .matcher(source)
                .find();
    }

    public static Long amount(
            List<Candidate<Long>> candidates, String text, UnderstandResponse ai) {
        return one(
                candidates,
                text,
                ai,
                c -> {
                    var parsed =
                            AmountParser.evidenceAmount(PhoneNumbers.withoutPhones(c.evidence()));
                    return c.value() > 0 && parsed.isPresent() && parsed.getAsLong() == c.value()
                            ? c.value()
                            : null;
                });
    }

    public static String phone(
            List<Candidate<String>> candidates, String text, UnderstandResponse ai) {
        return one(
                candidates,
                text,
                ai,
                c -> {
                    String value = PhoneNumbers.normalize(c.value());
                    return value != null && PhoneNumbers.matching(c.evidence()).contains(value)
                            ? value
                            : null;
                });
    }

    public static String reference(
            List<Candidate<String>> candidates, String text, UnderstandResponse ai) {
        return one(candidates, text, ai, c -> c.value().equals(c.evidence()) ? c.value() : null);
    }
}
