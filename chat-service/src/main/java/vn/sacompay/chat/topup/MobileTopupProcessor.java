package vn.sacompay.chat.topup;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import vn.sacompay.chat.ai.dto.UnderstandResponse;
import vn.sacompay.chat.ai.dto.UnderstandResponse.Candidate;
import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.application.ProcessedTurn;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.message.ChatCopy;
import vn.sacompay.chat.model.*;
import vn.sacompay.chat.support.*;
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
            MessageRequest input,
            MobileTopupDraft previous,
            UnderstandResponse output) {
        boolean action = input.type() == MessageType.ACTION;
        String text = Objects.toString(input.text(), "");
        if (action) DraftActions.validateAction(previous, input.action());
        if (!action && output != null && "cancel".equals(output.change_type())) {
            if (cancels(text))
                return new ProcessedTurn(
                        null,
                        ChatPhase.CHAT,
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
                                        accounts.isEmpty() ? null : accounts.getFirst().summary())
                                .build()
                        : previous.copy();
        var edit = draft.toBuilder();
        List<ChatBlock> notices = new ArrayList<>();
        if (action) {
            var changes = input.action().changes();
            if (changes.phoneNumber() != null)
                edit.phoneNumber(PhoneNumbers.normalize(changes.phoneNumber()));
            if (changes.amount() != null) edit.amount(changes.amount());
            if (changes.sourceAccountRef() != null) {
                var selected =
                        accounts.stream()
                                .filter(a -> Objects.equals(a.ref(), changes.sourceAccountRef()))
                                .findFirst()
                                .orElseThrow(
                                        () -> ApiException.bad("Tài khoản nguồn không hợp lệ."));
                edit.sourceAccount(selected.summary());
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
            List<SourceAccountOption> accounts,
            TopupCatalog catalog,
            List<ChatBlock> notices) {
        var provider = PhoneNumbers.provider(draft.phoneNumber());
        SourceAccountOption source =
                draft.sourceAccount() == null
                        ? null
                        : accounts.stream()
                                .filter(
                                        account ->
                                                Objects.equals(
                                                        account.ref(), draft.sourceAccount().ref()))
                                .findFirst()
                                .orElse(null);
        List<String> missing = new ArrayList<>();
        if (draft.phoneNumber() == null) missing.add("phone_number");
        else if (provider == null) missing.add("provider_code");
        if (draft.amount() == null) missing.add("amount");
        if (source == null) missing.add("source_account");
        Long total = draft.amount() == null ? null : Math.addExact(draft.amount(), catalog.fee());
        String policy = null;
        if (missing.isEmpty()) {
            if (source.balance() < total) policy = "TOPUP_BALANCE";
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
        ChatPhase phase =
                !missing.isEmpty()
                        ? ChatPhase.NEED_INFO
                        : ready ? ChatPhase.ENOUGH_INFO : ChatPhase.NEED_EDIT;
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
        ChatBlock.Text main =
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
        draft.status(ready ? "PENDING_CONFIRM" : "PENDING_INPUT");
        draft.providerCode(provider == null ? null : provider.code());
        draft.providerName(provider == null ? null : provider.name());
        draft.fee(catalog.fee());
        draft.totalAmount(total);
        draft.sourceAccount(source == null ? null : source.summary());
        draft.progress()
                .phase(phase)
                .missingFields(List.copyOf(missing))
                .lastQuestion(main.content())
                .policyCode(policy)
                .policyField(
                        policy == null
                                ? null
                                : policy.equals("TOPUP_BALANCE") ? "source_account" : "amount")
                .fieldStates(
                        FieldStates.empty()
                                .with(
                                        "phone_number",
                                        draft.phoneNumber() == null
                                                ? "missing"
                                                : provider == null ? "error" : "filled")
                                .with("amount", draft.amount() == null ? "missing" : "filled"));
        List<ChatBlock> blocks = new ArrayList<>();
        blocks.add(main);
        blocks.addAll(notices);
        blocks.add(ChatBlock.draft(draft));
        if (draft.amount() == null
                || "TOPUP_LIMIT".equals(policy)
                || "TOPUP_BALANCE".equals(policy)) {
            blocks.add(
                    new ChatBlock.AmountSuggestions(
                            draft.draftId(),
                            draft.version(),
                            catalog.amounts(),
                            catalog.defaultAmount()));
        }
        return new ProcessedTurn(draft.copy(), phase, List.copyOf(blocks));
    }

    private static Set<String> verifiedPhones(
            List<? extends Candidate<?>> candidates, String text) {
        Set<String> values = new LinkedHashSet<>();
        for (Candidate<?> candidate : candidates) {
            if (!evidenced(candidate, text) || !(candidate.value() instanceof String)) continue;
            String phone = PhoneNumbers.normalize(candidate.textValue());
            if (phone != null
                    && PhoneNumbers.matching(text).contains(phone)
                    && PhoneNumbers.matching(candidate.evidence()).contains(phone))
                values.add(phone);
        }
        return values;
    }

    private static Set<Long> verifiedAmounts(List<? extends Candidate<?>> candidates, String text) {
        Set<Long> values = new LinkedHashSet<>();
        var source = AmountParser.evidenceAmount(PhoneNumbers.withoutPhones(text));
        if (source.isEmpty()) return values;
        for (Candidate<?> candidate : candidates) {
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

    private static boolean evidenced(Candidate<?> candidate, String text) {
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

    private static ChatBlock.Text copy(String code, String vi, String en) {
        return new ChatBlock.Text(ChatCopy.local(vi, en), code);
    }

    private static ProcessedTurn unchanged(MobileTopupDraft draft) {
        return new ProcessedTurn(
                draft,
                draft == null ? ChatPhase.CHAT : draft.progress().phase(),
                List.of(
                        copy(
                                "TOPUP_UNCHANGED",
                                "Phiếu nạp tiền được giữ nguyên.",
                                "The topup draft is unchanged.")));
    }
}
