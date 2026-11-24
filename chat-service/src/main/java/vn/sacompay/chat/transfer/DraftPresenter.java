package vn.sacompay.chat.transfer;

import vn.sacompay.chat.application.ProcessedTurn;
import vn.sacompay.chat.message.ChatCopy;
import vn.sacompay.chat.support.Json;

import java.text.Normalizer;
import java.util.*;

/**
 * Chooses one main reply from verified draft state; keeps UI and history presentation identical.
 */
final class DraftPresenter {
    static ProcessedTurn present(TransferDraft d, List<Map<String, Object>> incoming) {
        if (d == null) return new ProcessedTurn(null, "CHAT", incoming);
        // Existing persisted drafts may still contain the old inline catalog.
        d.metadata().remove("bank_options");
        String content = Objects.toString(d.reference(), "");
        content =
                Normalizer.normalize(content, Normalizer.Form.NFD)
                        .replaceAll("\\p{M}", "")
                        .replace('đ', 'd')
                        .replace('Đ', 'D')
                        .replaceAll("[^A-Za-z0-9 .,/_-]", " ")
                        .replaceAll("\\s+", " ")
                        .strip();
        d.reference(
                content.isBlank()
                        ? "Chuyen tien Sami"
                        : content.substring(0, Math.min(content.length(), 190)));
        if (Boolean.TRUE.equals(d.metadata().get("_ask_reference"))) d.reference(null);
        List<String> missing = new ArrayList<>();
        if (d.bank() == null) missing.add("bank");
        if (d.account() == null) missing.add("account_no");
        if (d.amount() == null || d.amount() <= 0) missing.add("amount");
        boolean lookupFailed =
                d.bank() != null && d.account() != null && d.beneficiaryName() == null;
        if (lookupFailed) missing.add("beneficiary_name");
        if (Boolean.TRUE.equals(d.metadata().get("_ask_reference"))) missing.add("reference");
        if (!(d.sourceAccount() instanceof Map<?, ?> source)
                || source.get("ref") == null
                || source.get("display") == null) missing.add("source_account");
        boolean selection =
                d.metadata().get("_options") instanceof List<?> options && !options.isEmpty();
        boolean conflict = Boolean.TRUE.equals(d.metadata().get("_amount_conflict"));
        boolean policyError = d.metadata().get("_policy_code") != null;
        boolean clarify = Boolean.TRUE.equals(d.metadata().get("_clarify_correction"));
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
                            ? (d.beneficiaryName() == null ? "missing" : "verified")
                            : missing.contains(field) ? "missing" : "filled");
        if (lookupFailed) {
            states.put("bank", "error");
            states.put("account_no", "error");
            states.put("beneficiary_name", "error");
        }
        if (conflict) states.put("amount", "error");
        if (policyError)
            states.put(Objects.toString(d.metadata().get("_policy_field"), "amount"), "error");
        if (selection)
            states.put(
                    Objects.toString(d.metadata().get("_option_field"), "beneficiary_name"),
                    "warning");
        var sources = new LinkedHashMap<>(Json.map(d.metadata().get("sources")));
        sources.putIfAbsent("source_account", "default");
        sources.putIfAbsent("reference", "default");
        if (d.beneficiaryName() != null) sources.put("beneficiary_name", "name_inquiry");
        d.metadata().put("sources", sources);
        d.metadata().put("field_states", states);
        d.metadata().put("missing_fields", missing);
        d.metadata()
                .put(
                        "is_new_recipient",
                        d.beneficiaryName() != null
                                && Boolean.FALSE.equals(
                                        d.metadata().get("_recipient_in_contacts")));
        d.metadata().put("review_ready", ready);
        d.status(ready ? "PENDING_CONFIRM" : "PENDING_INPUT");
        d.metadata()
                .put(
                        "action_button",
                        Map.of("label", "Chưa hỗ trợ chuyển tiền trong demo", "enabled", false));
        String code =
                clarify
                        ? "DEMO-CLARIFY-CORRECTION"
                        : selection
                                ? (d.metadata().get("_option_field") == null
                                        ? "TB-93"
                                        : "DEMO-CHOOSE-VALUE")
                                : conflict
                                        ? "TB-31"
                                        : policyError
                                                ? (String) d.metadata().get("_policy_code")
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
                                                                                                                        d.metadata()
                                                                                                                                .get(
                                                                                                                                        "_origin"))
                                                                                                        ? "TB-02"
                                                                                                        : "beneficiary"
                                                                                                                        .equals(
                                                                                                                                d.metadata()
                                                                                                                                        .get(
                                                                                                                                                "_origin"))
                                                                                                                ? "TB-03"
                                                                                                                : "TB-36";
        d.metadata().put("_last_question", ChatCopy.text(code).get("content"));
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
        if (Boolean.FALSE.equals(d.metadata().get("_recipient_in_contacts"))
                && d.beneficiaryName() != null)
            blocks.add(ChatCopy.notice("TB-NEW-ACC-1", "warning"));
        if (Boolean.TRUE.equals(d.metadata().get("_was_corrected")))
            blocks.add(ChatCopy.notice("TB-26", "info"));
        for (Map<String, Object> item : incoming)
            if (!Objects.equals(item.get("tb_code"), mainCode)) blocks.add(item);
        var publicDraft = new LinkedHashMap<>(d.snapshot());
        publicDraft.keySet().removeIf(k -> k.startsWith("_"));
        blocks.add(Map.of("type", "transfer_draft", "draft", publicDraft));
        if (selection) {
            List<Map<String, Object>> options = new ArrayList<>();
            for (Object value : (List<?>) d.metadata().get("_options")) {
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
            block.put("draft_id", d.id());
            block.put("version", d.version());
            block.put(
                    "field",
                    Objects.toString(d.metadata().get("_option_field"), "beneficiary_name"));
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
                                    d.id(),
                                    "version",
                                    d.version(),
                                    "values",
                                    List.of(100000, 200000, 500000))));
        return new ProcessedTurn(d.snapshot(), phase, blocks);
    }
}
