package vn.sacompay.chat.transfer;

import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.message.ChatCopy;
import vn.sacompay.chat.support.Json;

import java.text.Normalizer;
import java.util.*;

/**
 * Chooses one main reply from verified draft state; keeps UI and history presentation identical.
 */
final class DraftPresenter {
    static TransferProcessor.Result present(
            Map<String, Object> d, List<Map<String, Object>> incoming, Fixtures fixtures) {
        if (d == null) return new TransferProcessor.Result(null, "CHAT", incoming);
        String content = Objects.toString(d.get("transfer_content"), "");
        content =
                Normalizer.normalize(content, Normalizer.Form.NFD)
                        .replaceAll("\\p{M}", "")
                        .replace('đ', 'd')
                        .replace('Đ', 'D')
                        .replaceAll("[^A-Za-z0-9 .,/_-]", " ")
                        .replaceAll("\\s+", " ")
                        .strip();
        d.put(
                "transfer_content",
                content.isBlank()
                        ? "Chuyen tien Sami"
                        : content.substring(0, Math.min(content.length(), 190)));
        if (Boolean.TRUE.equals(d.get("_ask_reference"))) d.put("transfer_content", null);
        List<String> missing = new ArrayList<>();
        if (d.get("target_bank") == null) missing.add("bank");
        if (d.get("target_account") == null) missing.add("account_no");
        if (!(d.get("amount") instanceof Number n) || n.longValue() <= 0) missing.add("amount");
        boolean lookupFailed =
                d.get("target_bank") != null
                        && d.get("target_account") != null
                        && d.get("beneficiary_name") == null;
        if (lookupFailed) missing.add("beneficiary_name");
        if (Boolean.TRUE.equals(d.get("_ask_reference"))) missing.add("reference");
        if (!(d.get("source_account") instanceof Map<?, ?> source)
                || source.get("ref") == null
                || source.get("display") == null) missing.add("source_account");
        boolean selection = d.get("_options") instanceof List<?> options && !options.isEmpty();
        boolean conflict = Boolean.TRUE.equals(d.get("_amount_conflict"));
        boolean policyError = d.get("_policy_code") != null;
        boolean clarify = Boolean.TRUE.equals(d.get("_clarify_correction"));
        boolean ready = missing.isEmpty() && !selection && !conflict && !policyError && !clarify;
        String phase =
                selection
                        ? "NEED_SELECTION"
                        : policyError ? "NEED_EDIT" : ready ? "ENOUGH_INFO" : "NEED_INFO";
        Map<String, Object> states = new LinkedHashMap<>();
        for (String field :
                List.of(
                        "bank",
                        "account_no",
                        "beneficiary_name",
                        "amount",
                        "source_account",
                        "reference"))
            states.put(
                    field,
                    field.equals("beneficiary_name")
                            ? (d.get("beneficiary_name") == null ? "missing" : "verified")
                            : missing.contains(field) ? "missing" : "filled");
        if (lookupFailed) {
            states.put("bank", "error");
            states.put("account_no", "error");
            states.put("beneficiary_name", "error");
        }
        if (conflict) states.put("amount", "error");
        if (policyError) states.put(Objects.toString(d.get("_policy_field"), "amount"), "error");
        if (selection)
            states.put(Objects.toString(d.get("_option_field"), "beneficiary_name"), "warning");
        var sources = new LinkedHashMap<>(Json.map(d.get("sources")));
        sources.putIfAbsent("source_account", "default");
        sources.putIfAbsent("reference", "default");
        if (d.get("beneficiary_name") != null) sources.put("beneficiary_name", "name_inquiry");
        d.put("sources", sources);
        d.put("field_states", states);
        d.put("missing_fields", missing);
        d.put("bank_options", fixtures.supportedBanks());
        d.put(
                "is_new_recipient",
                d.get("beneficiary_name") != null
                        && Boolean.FALSE.equals(d.get("_recipient_in_contacts")));
        d.put("review_ready", ready);
        d.put("status", ready ? "PENDING_CONFIRM" : "PENDING_INPUT");
        d.put(
                "action_button",
                Map.of("label", "Chưa hỗ trợ chuyển tiền trong demo", "enabled", false));
        String code =
                clarify
                        ? "DEMO-CLARIFY-CORRECTION"
                        : selection
                                ? (d.get("_option_field") == null ? "TB-93" : "DEMO-CHOOSE-VALUE")
                                : conflict
                                        ? "TB-31"
                                        : policyError
                                                ? (String) d.get("_policy_code")
                                                : missing.contains("bank")
                                                        ? "TB-08"
                                                        : missing.contains("account_no")
                                                                ? "DEMO-ASK-ACCOUNT"
                                                                : lookupFailed
                                                                        ? "DEMO-LOOKUP-NOT-FOUND"
                                                                        : missing.contains("amount")
                                                                                ? "DEMO-ASK-AMOUNT"
                                                                                : missing.contains(
                                                                                                "reference")
                                                                                        ? "DEMO-ASK-REFERENCE"
                                                                                        : missing
                                                                                                        .contains(
                                                                                                                "source_account")
                                                                                                ? "DEMO-SOURCE-UNAVAILABLE"
                                                                                                : "qr"
                                                                                                                .equals(
                                                                                                                        d
                                                                                                                                .get(
                                                                                                                                        "_origin"))
                                                                                                        ? "TB-02"
                                                                                                        : "beneficiary"
                                                                                                                        .equals(
                                                                                                                                d
                                                                                                                                        .get(
                                                                                                                                                "_origin"))
                                                                                                                ? "TB-03"
                                                                                                                : "TB-36";
        d.put("_last_question", ChatCopy.text(code).get("content"));
        String mainCode = code;
        for (Map<String, Object> item : incoming) {
            String candidate = Objects.toString(item.get("tb_code"), "");
            if (Set.of("TB-91", "TB-94", "TB-12", "TB-10").contains(candidate)) {
                mainCode = candidate;
                break;
            }
        }
        Map<String, Object> main = ChatCopy.text(mainCode);
        List<Map<String, Object>> blocks = new ArrayList<>();
        blocks.add(main);
        if (Boolean.FALSE.equals(d.get("_recipient_in_contacts"))
                && d.get("beneficiary_name") != null)
            blocks.add(ChatCopy.notice("TB-NEW-ACC-1", "warning"));
        if (Boolean.TRUE.equals(d.get("_was_corrected")))
            blocks.add(ChatCopy.notice("TB-26", "info"));
        for (Map<String, Object> item : incoming)
            if (!Objects.equals(item.get("tb_code"), mainCode)) blocks.add(item);
        var publicDraft = new LinkedHashMap<>(d);
        publicDraft.keySet().removeIf(k -> k.startsWith("_"));
        blocks.add(Map.of("type", "transfer_draft", "draft", publicDraft));
        if (selection) {
            List<Map<String, Object>> options = new ArrayList<>();
            for (Object value : (List<?>) d.get("_options")) {
                Map<String, Object> item = Json.map(value);
                options.add(
                        Map.of(
                                "ref",
                                item.get("ref"),
                                "label",
                                item.get("label"),
                                "detail",
                                item.get("detail")));
            }
            var block = new LinkedHashMap<String, Object>();
            block.put("type", "option_list");
            block.put("draft_id", d.get("draft_id"));
            block.put("version", d.get("version"));
            block.put("field", Objects.toString(d.get("_option_field"), "beneficiary_name"));
            block.put("options", options);
            blocks.add(block);
        }
        if (code.equals("DEMO-ASK-AMOUNT"))
            blocks.add(
                    new LinkedHashMap<>(
                            Map.of(
                                    "type",
                                    "amount_suggestions",
                                    "draft_id",
                                    d.get("draft_id"),
                                    "version",
                                    d.get("version"),
                                    "values",
                                    List.of(100000, 200000, 500000))));
        if (ready) blocks.add(ChatCopy.notice("TB-30", "info"));
        return new TransferProcessor.Result(d, phase, blocks);
    }
}
