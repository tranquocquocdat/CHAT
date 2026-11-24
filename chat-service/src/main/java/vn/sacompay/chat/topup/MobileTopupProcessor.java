package vn.sacompay.chat.topup;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import vn.sacompay.chat.ai.dto.UnderstandResponse;
import vn.sacompay.chat.ai.dto.UnderstandResponse.Candidate;
import vn.sacompay.chat.application.ProcessedTurn;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.message.ChatCopy;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.topup.MobileTopupDraft.SourceAccount;
import vn.sacompay.chat.transfer.AmountParser;
import vn.sacompay.chat.transfer.DraftActions;

import java.util.*;

/** Read-only topup review flow. Never creates a payment or calls MFA. */
@Component
@RequiredArgsConstructor
public class MobileTopupProcessor {
    private final Fixtures fixtures;

    public ProcessedTurn process(
            String owner,
            Map<String, Object> input,
            Map<String, Object> previous,
            UnderstandResponse output) {
        boolean action = "ACTION".equals(input.get("type"));
        String text = Objects.toString(input.get("text"), "");
        if (action) DraftActions.validateAction(previous, Json.map(input.get("action")));
        if (!action && output != null && "cancel".equals(output.change_type())) {
            if (cancels(text))
                return new ProcessedTurn(
                        null,
                        "CHAT",
                        List.of(
                                copy(
                                        "TOPUP_CANCELLED",
                                        "Đã hủy phiếu nạp tiền. Bạn cần hỗ trợ gì thêm?",
                                        "The topup draft was cancelled.")),
                        previous != null);
            return unchanged(previous);
        }
        var accounts = fixtures.sources(owner);
        var catalog = fixtures.topupCatalog();
        boolean fresh =
                previous == null
                        || (!action
                                && output != null
                                && "new".equals(output.relation())
                                && !"correction".equals(output.change_type()));
        var draft =
                fresh
                        ? MobileTopupDraft.builder()
                                .draftId(Json.id())
                                .version(1)
                                .sourceAccount(
                                        accounts.isEmpty()
                                                ? null
                                                : SourceAccount.from(accounts.getFirst()))
                                .build()
                        : MobileTopupDraft.from(previous);
        var edit = draft.toBuilder();
        List<Map<String, Object>> notices = new ArrayList<>();
        if (action) {
            var changes = Json.map(Json.map(input.get("action")).get("changes"));
            if (changes.containsKey("phone_number"))
                edit.phoneNumber(PhoneNumbers.normalize((String) changes.get("phone_number")));
            if (changes.containsKey("amount"))
                edit.amount(((Number) changes.get("amount")).longValue());
            if (changes.containsKey("source_account_ref")) {
                var selected =
                        accounts.stream()
                                .filter(
                                        a ->
                                                Objects.equals(
                                                        a.get("ref"),
                                                        changes.get("source_account_ref")))
                                .findFirst()
                                .orElseThrow(
                                        () -> ApiException.bad("Tài khoản nguồn không hợp lệ."));
                edit.sourceAccount(SourceAccount.from(selected));
            }
        } else if (output != null
                && !"other".equals(output.relation())
                && !"none".equals(output.change_type())) {
            String folded = Fixtures.normalize(text);
            boolean correction = "correction".equals(output.change_type());
            if (correction && !output.candidates("phone_number").isEmpty()) edit.phoneNumber(null);
            if (correction && !output.candidates("amount").isEmpty()) edit.amount(null);
            boolean rejectedAmount =
                    folded.matches("(?s).*(?:sai (?:so tien|menh gia)|(?:so tien|menh gia) sai).*")
                            && !folded.matches(
                                    "(?s).*\\b(?:sua|doi|thanh|dung la|khong sai|giu nguyen)\\b.*");
            if (folded.matches("(?s).*(?:sai (?:so dien thoai|sdt)|(?:so dien thoai|sdt) sai).*"))
                edit.phoneNumber(null);
            if (folded.matches("(?s).*(?:sai (?:so tien|menh gia)|(?:so tien|menh gia) sai).*"))
                edit.amount(null);
            var phones = verifiedPhones(output.candidates("phone_number"), text);
            if (PhoneNumbers.matching(text).size() > 1 || phones.size() > 1) {
                edit.phoneNumber(null);
                notices.add(
                        copy(
                                "TOPUP_CHOOSE_PHONE",
                                "Có nhiều số điện thoại. Bạn hãy nhập một số cần nạp.",
                                "Please enter one phone number."));
            } else if (phones.size() == 1) edit.phoneNumber(phones.iterator().next());
            else if (!output.candidates("phone_number").isEmpty()
                    && folded.matches("(?s).*(?:so dien thoai|sdt|cho so).*"))
                edit.phoneNumber(null);

            var amounts = verifiedAmounts(output.candidates("amount"), text);
            if (amounts.size() == 1 && !rejectedAmount) edit.amount(amounts.iterator().next());
            else if (amounts.size() > 1
                    || (!output.candidates("amount").isEmpty()
                            && AmountParser.evidenceAmount(PhoneNumbers.withoutPhones(text))
                                    .isPresent())) edit.amount(null);
        }
        draft = edit.build();
        if (draft.amount() != null && !catalog.amounts().contains(draft.amount())) {
            notices.add(
                    copy(
                            "TOPUP_UNSUPPORTED_AMOUNT",
                            "Mệnh giá này không được hỗ trợ. Bạn hãy chọn một mệnh giá bên dưới.",
                            "This denomination is not supported. Please select an available amount."));
            draft = draft.toBuilder().amount(null).build();
        }
        return present(owner, draft, accounts, catalog, notices);
    }

    private ProcessedTurn present(
            String owner,
            MobileTopupDraft draft,
            List<Map<String, Object>> accounts,
            TopupCatalog catalog,
            List<Map<String, Object>> notices) {
        var provider = PhoneNumbers.provider(draft.phoneNumber());
        Map<String, Object> source =
                draft.sourceAccount() == null
                        ? Map.of()
                        : accounts.stream()
                                .filter(
                                        account ->
                                                Objects.equals(
                                                        account.get("ref"),
                                                        draft.sourceAccount().ref()))
                                .findFirst()
                                .orElse(Map.of());
        List<String> missing = new ArrayList<>();
        if (draft.phoneNumber() == null) missing.add("phone_number");
        else if (provider == null) missing.add("provider_code");
        if (draft.amount() == null) missing.add("amount");
        if (source.isEmpty()) missing.add("source_account");
        Long total = draft.amount() == null ? null : Math.addExact(draft.amount(), catalog.fee());
        String policy = null;
        if (missing.isEmpty()) {
            if (!(source.get("balance") instanceof Number balance))
                policy = "TOPUP_SOURCE_UNAVAILABLE";
            else if (balance.longValue() < total) policy = "TOPUP_BALANCE";
            else {
                try {
                    var limits = fixtures.topupLimits(owner);
                    if (draft.amount() > limits.perTransaction() || total > limits.remainingDaily())
                        policy = "TOPUP_LIMIT";
                } catch (RuntimeException e) {
                    policy = "TOPUP_LIMIT_UNAVAILABLE";
                }
            }
        }
        boolean ready = missing.isEmpty() && policy == null;
        String phase = !missing.isEmpty() ? "NEED_INFO" : ready ? "ENOUGH_INFO" : "NEED_EDIT";
        String code =
                policy != null
                        ? policy
                        : missing.contains("phone_number")
                                ? "TOPUP_ASK_PHONE"
                                : missing.contains("provider_code")
                                        ? "TOPUP_PROVIDER"
                                        : missing.contains("amount")
                                                ? "TOPUP_ASK_AMOUNT"
                                                : missing.contains("source_account")
                                                        ? "TOPUP_SOURCE_UNAVAILABLE"
                                                        : "TOPUP_READY";
        Map<String, Object> main =
                switch (code) {
                    case "TOPUP_ASK_PHONE" ->
                            copy(
                                    code,
                                    "Bạn muốn nạp cho số điện thoại nào?",
                                    "Which phone number would you like to top up?");
                    case "TOPUP_ASK_AMOUNT" ->
                            copy(
                                    code,
                                    "Bạn muốn nạp mệnh giá nào?",
                                    "Which topup amount would you like?");
                    case "TOPUP_PROVIDER" ->
                            copy(
                                    code,
                                    "Đầu số này chưa có trong danh mục demo. Bạn hãy nhập số khác.",
                                    "This phone prefix is not supported by the demo.");
                    case "TOPUP_BALANCE" ->
                            copy(
                                    code,
                                    "Tài khoản không đủ số dư. Bạn hãy chọn nguồn tiền hoặc mệnh giá khác.",
                                    "Insufficient balance. Select another account or amount.");
                    case "TOPUP_LIMIT" ->
                            copy(
                                    code,
                                    "Mệnh giá vượt hạn mức nạp còn lại. Bạn hãy chọn mệnh giá nhỏ hơn.",
                                    "The amount exceeds the remaining topup limit.");
                    case "TOPUP_LIMIT_UNAVAILABLE" ->
                            copy(
                                    code,
                                    "Chưa kiểm tra được hạn mức nạp. Bạn vui lòng thử lại.",
                                    "The topup limit could not be checked. Please try again.");
                    case "TOPUP_SOURCE_UNAVAILABLE" ->
                            copy(
                                    code,
                                    "Chưa xác định được tài khoản nguồn khả dụng.",
                                    "No usable source account was found.");
                    default ->
                            copy(
                                    code,
                                    "Vui lòng kiểm tra thông tin trên phiếu nạp tiền.",
                                    "Please review the topup details.");
                };
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("draft_id", draft.draftId());
        view.put("version", draft.version());
        view.put("_task_type", TaskType.TOPUP.code());
        view.put("task_type", TaskType.TOPUP.code());
        view.put("status", ready ? "PENDING_CONFIRM" : "PENDING_INPUT");
        view.put("phone_number", draft.phoneNumber());
        view.put("provider_code", provider == null ? null : provider.code());
        view.put("provider_name", provider == null ? null : provider.name());
        view.put("amount", draft.amount());
        view.put("fee", catalog.fee());
        view.put("total_amount", total);
        view.put(
                "source_account",
                source.isEmpty()
                        ? null
                        : Map.of("ref", source.get("ref"), "display", source.get("display")));
        view.put("missing_fields", missing);
        view.put("_phase", phase);
        view.put("_last_question", main.get("content"));
        view.put("_settings_fallback", catalog.fallback());
        if (policy != null)
            view.put("_policy_field", policy.equals("TOPUP_BALANCE") ? "source_account" : "amount");
        view.put(
                "field_states",
                Map.of(
                        "phone_number",
                        draft.phoneNumber() == null
                                ? "missing"
                                : provider == null ? "error" : "filled",
                        "amount",
                        draft.amount() == null ? "missing" : "filled"));
        List<Map<String, Object>> blocks = new ArrayList<>();
        blocks.add(main);
        blocks.addAll(notices);
        blocks.add(Map.of("type", "topup_draft", "draft", new LinkedHashMap<>(view)));
        if (draft.amount() == null
                || "TOPUP_LIMIT".equals(policy)
                || "TOPUP_BALANCE".equals(policy)) {
            var choices = new LinkedHashMap<String, Object>();
            choices.put("type", "amount_suggestions");
            choices.put("draft_id", draft.draftId());
            choices.put("version", draft.version());
            choices.put("values", catalog.amounts());
            if (catalog.defaultAmount() != null)
                choices.put("default_value", catalog.defaultAmount());
            blocks.add(choices);
        }
        return new ProcessedTurn(view, phase, blocks);
    }

    private static Set<String> verifiedPhones(List<Candidate> candidates, String text) {
        Set<String> values = new LinkedHashSet<>();
        for (Candidate candidate : candidates) {
            if (!evidenced(candidate, text) || !(candidate.value() instanceof String)) continue;
            String phone = PhoneNumbers.normalize(candidate.textValue());
            if (phone != null
                    && PhoneNumbers.matching(text).contains(phone)
                    && PhoneNumbers.matching(candidate.evidence()).contains(phone))
                values.add(phone);
        }
        return values;
    }

    private static Set<Long> verifiedAmounts(List<Candidate> candidates, String text) {
        Set<Long> values = new LinkedHashSet<>();
        var source = AmountParser.evidenceAmount(PhoneNumbers.withoutPhones(text));
        if (source.isEmpty()) return values;
        for (Candidate candidate : candidates) {
            if (!evidenced(candidate, text) || candidate.amountValue() == null) continue;
            var evidence =
                    AmountParser.evidenceAmount(PhoneNumbers.withoutPhones(candidate.evidence()));
            if (evidence.isPresent()
                    && evidence.getAsLong() == candidate.amountValue()
                    && source.getAsLong() == candidate.amountValue())
                values.add(candidate.amountValue());
        }
        return values;
    }

    private static boolean evidenced(Candidate candidate, String text) {
        return candidate != null
                && "text".equals(candidate.from())
                && candidate.evidence() != null
                && !candidate.evidence().isBlank()
                && text.contains(candidate.evidence());
    }

    private static boolean cancels(String text) {
        return Fixtures.normalize(text)
                .matches(
                        "^(?:sami[, ]+)?(?:(?:thoi|vui long) )?(?:huy(?: (?:nap(?: tien)?(?: dien thoai)?|phieu(?: nap)?|giao dich))?(?: (?:nay|di|nhe))?|khong nap nua|cancel)[.!?\\s]*$");
    }

    private static Map<String, Object> copy(String code, String vi, String en) {
        return Map.of("type", "text", "tb_code", code, "content", ChatCopy.local(vi, en));
    }

    private static ProcessedTurn unchanged(Map<String, Object> draft) {
        return new ProcessedTurn(
                draft,
                draft == null ? "CHAT" : Objects.toString(draft.get("_phase"), "NEED_INFO"),
                List.of(
                        copy(
                                "TOPUP_UNCHANGED",
                                "Phiếu nạp tiền được giữ nguyên.",
                                "The topup draft is unchanged.")));
    }
}
