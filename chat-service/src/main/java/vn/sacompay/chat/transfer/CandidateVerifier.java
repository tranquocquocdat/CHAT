package vn.sacompay.chat.transfer;

import vn.sacompay.chat.ai.dto.UnderstandResponse;
import vn.sacompay.chat.ai.dto.UnderstandResponse.Candidate;
import vn.sacompay.chat.api.dto.ChatBlock;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.message.ChatCopy;
import vn.sacompay.chat.support.AccountIdentifier;

import java.util.*;

/** Validates candidate evidence before any draft mutation. */
final class CandidateVerifier {
    record Verified(String value, boolean ambiguous, List<String> choices) {}

    /**
     * Only verified distinct values count. Differing verified candidates never silently select one.
     */
    static Verified verify(
            Fixtures fixtures,
            List<? extends Candidate<?>> candidates,
            String text,
            UnderstandResponse output,
            String field,
            List<ChatBlock> notices) {
        if (candidates == null) return new Verified(null, false, List.of());
        Set<String> values = new LinkedHashSet<>();
        for (Candidate<?> c : candidates) {
            if (c == null || c.value() == null || c.evidence() == null || c.from() == null)
                continue;
            String evidence = Objects.toString(c.evidence(), "");
            String origin = c.from();
            String source;
            if (origin.equals("text")) source = text;
            else if (origin.equals("image") && output.imageStatus().equals("OK"))
                source =
                        output.imageDescription()
                                .replaceAll("(?m)^\\s*\\[QR[^\\r\\n]*", "")
                                .replaceAll("(?m)^.*\\[không đọc rõ\\].*$", "");
            else continue;
            if (evidence.isBlank() || !source.contains(evidence)) continue;
            Object value = c.value();
            if (field.equals("amount")) {
                var amount = AmountParser.evidenceAmount(evidence);
                if (c.amountValue() != null
                        && amount.isPresent()
                        && amount.getAsLong() == c.amountValue())
                    values.add(Long.toString(c.amountValue()));
            } else if (!(value instanceof String)) continue;
            else if (field.equals("bank")) {
                String a = fixtures.bankCode(c.textValue()), b = fixtures.bankCode(evidence);
                if (a != null && a.equals(b)) values.add(a);
                else if (fixtures.verifiedUnsupportedBank(c.textValue(), evidence))
                    notices.add(ChatCopy.notice("DEMO-UNSUPPORTED-BANK", "warning"));
            } else if (field.equals("account_no")) {
                String account = evidence.replaceAll("[\\s-]", "");
                if (AccountIdentifier.valid(account) && account.equals(c.textValue()))
                    values.add(account);
            } else if (c.textValue().equals(evidence) && evidence.length() <= 190)
                values.add(evidence);
        }
        if (values.size() > 1) {
            notices.add(
                    TransferProcessor.notice(
                            "MULTIPLE_CANDIDATES",
                            "Có nhiều giá trị cho "
                                    + field
                                    + ". Quý khách vui lòng chọn một giá trị."));
            return new Verified(null, true, List.copyOf(values));
        }
        return new Verified(
                values.isEmpty() ? null : values.iterator().next(), false, List.copyOf(values));
    }
}
