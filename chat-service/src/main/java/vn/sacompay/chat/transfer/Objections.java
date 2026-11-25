package vn.sacompay.chat.transfer;

import vn.sacompay.chat.ai.AiContract;
import vn.sacompay.chat.ai.dto.UnderstandResponse;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.support.DraftField;

import java.util.*;

/** Deterministic invalidation of rejected fields, never an instruction to transfer. */
final class Objections {
    static boolean rejectedMention(String text, String field, String evidence) {
        String label =
                switch (field) {
                    case DraftField.AMOUNT -> "so tien|tien";
                    case DraftField.BANK -> "ngan hang|nguoi nhan|nguoi thu huong";
                    case DraftField.ACCOUNT_NO -> "so tai khoan|stk|nguoi nhan|nguoi thu huong";
                    case DraftField.REFERENCE -> "noi dung";
                    default -> "nguoi nhan|nguoi thu huong";
                };
        String folded = Fixtures.normalize(text), needle = Fixtures.normalize(evidence);
        if (needle.isBlank()) return false;
        int cursor = 0;
        for (String clause : folded.split("[,;.!?](?![0-9])|(?<![0-9])[,;.!?]|\\bnhung\\b")) {
            int start = folded.indexOf(clause, cursor), end = start + clause.length();
            cursor = end;
            boolean overlaps = false;
            for (int at = folded.indexOf(needle); at >= 0; at = folded.indexOf(needle, at + 1))
                if (at < end && at + needle.length() > start) {
                    overlaps = true;
                    break;
                }
            if (overlaps
                    && clause.matches("(?s).*\\bsai\\b.*")
                    && clause.matches("(?s).*\\b(?:" + label + ")\\b.*")
                    && !clause.matches("(?s).*\\b(?:sua|doi|dung la|thanh|thay bang|phai la)\\b.*"))
                return true;
        }
        return false;
    }

    static Set<String> detect(String text, UnderstandResponse output) {
        String folded = Fixtures.normalize(text);
        Set<String> fields = new LinkedHashSet<>();
        Set<String> denied = new HashSet<>();
        var labels =
                Map.of(
                        DraftField.AMOUNT,
                        "so tien|tien",
                        DraftField.BANK,
                        "ngan hang",
                        DraftField.ACCOUNT_NO,
                        "so tai khoan|stk",
                        DraftField.REFERENCE,
                        "noi dung");
        boolean whollyNegated =
                folded.matches("(?s).*\\b(khong sai|khong phai sai|dung sua|giu nguyen)\\b.*")
                        && !folded.matches("(?s).*[,;.!?].*|.*\\bnhung\\b.*");
        for (String clause : folded.split("[,;.!?]|\\b(?:nhung|con|va)\\b")) {
            boolean negative =
                    clause.matches("(?s).*\\b(khong sai|khong phai sai|dung sua|giu nguyen)\\b.*");
            for (var entry : labels.entrySet()) {
                if (negative && clause.matches("(?s).*\\b(?:" + entry.getValue() + ")\\b.*")) {
                    denied.add(entry.getKey());
                    continue;
                }
                if (!negative
                        && clause.matches(
                                "(?s).*\\b(?:sai (?:"
                                        + entry.getValue()
                                        + ")|(?:"
                                        + entry.getValue()
                                        + ") (?:bi )?sai)\\b.*")) fields.add(entry.getKey());
            }
            if (!negative
                    && clause.matches(
                            "(?s).*\\b(?:sai (?:nguoi nhan|nguoi thu huong)|(?:nguoi nhan|nguoi thu huong) (?:bi )?sai)\\b.*"))
                fields.addAll(List.of(DraftField.BANK, DraftField.ACCOUNT_NO));
        }
        var objection = output.objection();
        String evidence = objection == null ? "" : Objects.toString(objection.evidence(), "");
        if (!whollyNegated
                && !denied.contains(
                        (objection == null ? "" : Objects.toString(objection.field(), "")))
                && Set.of(
                                DraftField.AMOUNT,
                                DraftField.BANK,
                                DraftField.ACCOUNT_NO,
                                DraftField.REFERENCE)
                        .contains(
                                (objection == null ? "" : Objects.toString(objection.field(), "")))
                && !evidence.isBlank()
                && text.contains(evidence))
            fields.add((objection == null ? "" : Objects.toString(objection.field(), "")));
        if (fields.isEmpty() && folded.matches("(?:sai roi|sai|khong dung)(?:[.!?\\s]*)"))
            fields.add(AiContract.INTENT_UNKNOWN);
        return fields;
    }

    static void clear(TransferDraft draft, Set<String> fields) {
        draft.clarifyCorrection(false);
        if (fields.contains(AiContract.INTENT_UNKNOWN)) {
            draft.clarifyCorrection(true);
            return;
        }
        for (String field : fields) {
            switch (field) {
                case DraftField.BANK -> draft.bank(null);
                case DraftField.ACCOUNT_NO -> draft.account(null);
                case DraftField.AMOUNT -> draft.amount(null);
                case DraftField.REFERENCE -> draft.reference(null);
                default -> throw new IllegalArgumentException("Unsupported draft field: " + field);
            }
        }
        if (fields.contains(DraftField.BANK) || fields.contains(DraftField.ACCOUNT_NO)) {
            draft.beneficiaryName(null);
            draft.recipientInContacts(null);
            draft.origin(AiContract.SOURCE_TEXT);
        }
        if (fields.contains(DraftField.AMOUNT)) draft.amountConflict(false);
        if (fields.contains(DraftField.REFERENCE)) draft.askReference(true);
        draft.clearOptions();
        draft.candidateChoices(CandidateChoices.empty());
    }
}
