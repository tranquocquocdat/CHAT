package vn.sacompay.chat.transfer;

import vn.sacompay.chat.ai.dto.UnderstandResponse;

import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.support.Json;

import java.util.*;

/** Deterministic invalidation of rejected fields, never an instruction to transfer. */
final class Objections {
    static boolean rejectedMention(String text, String field, String evidence) {
        String label =
                switch (field) {
                    case "amount" -> "so tien|tien";
                    case "bank" -> "ngan hang|nguoi nhan|nguoi thu huong";
                    case "account_no" -> "so tai khoan|stk|nguoi nhan|nguoi thu huong";
                    case "reference" -> "noi dung";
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
                        "amount",
                        "so tien|tien",
                        "bank",
                        "ngan hang",
                        "account_no",
                        "so tai khoan|stk",
                        "reference",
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
                fields.addAll(List.of("bank", "account_no"));
        }
        var objection = output.objection();
        String evidence = objection == null ? "" : Objects.toString(objection.evidence(), "");
        if (!whollyNegated
                && !denied.contains(
                        (objection == null ? "" : Objects.toString(objection.field(), "")))
                && Set.of("amount", "bank", "account_no", "reference")
                        .contains(
                                (objection == null ? "" : Objects.toString(objection.field(), "")))
                && !evidence.isBlank()
                && text.contains(evidence))
            fields.add((objection == null ? "" : Objects.toString(objection.field(), "")));
        if (fields.isEmpty() && folded.matches("(?:sai roi|sai|khong dung)(?:[.!?\\s]*)"))
            fields.add("unknown");
        return fields;
    }

    static void clear(TransferDraft draft, Set<String> fields) {
        draft.metadata().remove("_clarify_correction");
        if (fields.contains("unknown")) {
            draft.metadata().put("_clarify_correction", true);
            return;
        }
        var sources = new LinkedHashMap<>(Json.map(draft.metadata().get("sources")));
        for (String field : fields) {
            String key =
                    switch (field) {
                        case "bank" -> "target_bank";
                        case "account_no" -> "target_account";
                        case "reference" -> "transfer_content";
                        default -> field;
                    };
            draft.clearField(key);
            sources.remove(field);
        }
        if (fields.contains("bank") || fields.contains("account_no")) {
            draft.beneficiaryName(null);
            draft.metadata().remove("_recipient_in_contacts");
            sources.remove("beneficiary_name");
            draft.metadata().put("_origin", "text");
        }
        if (fields.contains("amount")) draft.metadata().remove("_amount_conflict");
        if (fields.contains("reference")) draft.metadata().put("_ask_reference", true);
        draft.metadata().put("sources", sources);
        draft.metadata().remove("_options");
        draft.metadata().remove("_option_field");
        draft.metadata().remove("_candidate_choices");
    }
}
