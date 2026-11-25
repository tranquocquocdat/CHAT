package vn.sacompay.chat.transfer;

import vn.sacompay.chat.api.dto.ChatBlock;
import vn.sacompay.chat.application.ProcessedTurn;
import vn.sacompay.chat.message.ChatCopy;
import vn.sacompay.chat.model.FieldStates;
import vn.sacompay.chat.support.ChatPhase;

import java.text.Normalizer;
import java.util.*;

/** One main reply from verified state, with the same public snapshot for POST and history. */
final class DraftPresenter {
    static ProcessedTurn present(TransferDraft draft, List<ChatBlock> incoming, boolean corrected) {
        if (draft == null) return new ProcessedTurn(null, ChatPhase.CHAT, incoming);
        String content =
                Normalizer.normalize(Objects.toString(draft.reference(), ""), Normalizer.Form.NFD)
                        .replaceAll("\\p{M}", "")
                        .replace('đ', 'd')
                        .replace('Đ', 'D')
                        .replaceAll("[^A-Za-z0-9 .,/_-]", " ")
                        .replaceAll("\\s+", " ")
                        .strip();
        draft.reference(
                content.isBlank()
                        ? "Chuyen tien Sami"
                        : content.substring(0, Math.min(content.length(), 190)));
        if (draft.askReference()) draft.reference(null);

        List<String> missing = new ArrayList<>();
        if (draft.bank() == null) missing.add("bank");
        if (draft.account() == null) missing.add("account_no");
        if (draft.amount() == null || draft.amount() <= 0) missing.add("amount");
        boolean lookupFailed =
                draft.bank() != null && draft.account() != null && draft.beneficiaryName() == null;
        if (lookupFailed) missing.add("beneficiary_name");
        if (draft.askReference()) missing.add("reference");
        if (draft.sourceAccount() == null
                || draft.sourceAccount().ref() == null
                || draft.sourceAccount().display() == null) missing.add("source_account");
        boolean selection = !draft.options().isEmpty();
        boolean policyError = draft.progress().policyCode() != null;
        boolean ready =
                missing.isEmpty()
                        && !selection
                        && !draft.amountConflict()
                        && !policyError
                        && !draft.clarifyCorrection();
        ChatPhase phase =
                selection
                        ? ChatPhase.NEED_SELECTION
                        : policyError
                                ? ChatPhase.NEED_EDIT
                                : ready ? ChatPhase.ENOUGH_INFO : ChatPhase.NEED_INFO;
        FieldStates states = FieldStates.empty();
        for (String field :
                List.of(
                        "bank",
                        "account_no",
                        "beneficiary_name",
                        "amount",
                        "source_account",
                        "reference"))
            states =
                    states.with(
                            field,
                            field.equals("beneficiary_name")
                                    ? draft.beneficiaryName() == null ? "missing" : "verified"
                                    : missing.contains(field) ? "missing" : "filled");
        if (lookupFailed)
            states =
                    states.with("bank", "error")
                            .with("account_no", "error")
                            .with("beneficiary_name", "error");
        if (draft.amountConflict()) states = states.with("amount", "error");
        if (policyError)
            states =
                    states.with(
                            Objects.toString(draft.progress().policyField(), "amount"), "error");
        if (selection)
            states =
                    states.with(
                            Objects.toString(draft.optionField(), "beneficiary_name"), "warning");
        draft.progress().phase(phase).missingFields(List.copyOf(missing)).fieldStates(states);
        draft.status(ready ? "PENDING_CONFIRM" : "PENDING_INPUT");

        String code = questionCode(draft, missing, lookupFailed, selection, policyError);
        draft.progress().lastQuestion(ChatCopy.text(code).content());
        String mainCode =
                incoming.stream()
                        .map(DraftPresenter::code)
                        .filter(c -> Set.of("TB-91", "TB-94", "TB-12", "TB-10").contains(c))
                        .findFirst()
                        .orElse(code);
        List<ChatBlock> blocks = new ArrayList<>();
        blocks.add(ChatCopy.text(mainCode));
        if (Boolean.FALSE.equals(draft.recipientInContacts()) && draft.beneficiaryName() != null)
            blocks.add(ChatCopy.notice("TB-NEW-ACC-1", "warning"));
        if (corrected) blocks.add(ChatCopy.notice("TB-26", "info"));
        incoming.stream()
                .filter(item -> !Objects.equals(code(item), mainCode))
                .forEach(blocks::add);
        blocks.add(ChatBlock.draft(draft));
        if (selection)
            blocks.add(
                    new ChatBlock.Options(
                            draft.draftId(),
                            draft.version(),
                            Objects.toString(draft.optionField(), "beneficiary_name"),
                            draft.options().stream()
                                    .map(o -> new ChatBlock.Option(o.ref(), o.label(), o.detail()))
                                    .toList()));
        if (code.equals("DEMO-ASK-AMOUNT"))
            blocks.add(
                    new ChatBlock.AmountSuggestions(
                            draft.draftId(),
                            draft.version(),
                            List.of(100000L, 200000L, 500000L),
                            null));
        return new ProcessedTurn(draft.copy(), phase, List.copyOf(blocks));
    }

    private static String questionCode(
            TransferDraft draft,
            List<String> missing,
            boolean lookupFailed,
            boolean selection,
            boolean policyError) {
        if (draft.clarifyCorrection()) return "DEMO-CLARIFY-CORRECTION";
        if (selection) return draft.optionField() == null ? "TB-93" : "DEMO-CHOOSE-VALUE";
        if (draft.amountConflict()) return "TB-31";
        if (policyError) return draft.progress().policyCode();
        if (missing.contains("bank")) return "TB-08";
        if (missing.contains("account_no")) return "DEMO-ASK-ACCOUNT";
        if (lookupFailed) return "DEMO-LOOKUP-NOT-FOUND";
        if (missing.contains("amount")) return "DEMO-ASK-AMOUNT";
        if (missing.contains("reference")) return "DEMO-ASK-REFERENCE";
        if (missing.contains("source_account")) return "DEMO-SOURCE-UNAVAILABLE";
        return "qr".equals(draft.origin())
                ? "TB-02"
                : "beneficiary".equals(draft.origin()) ? "TB-03" : "TB-36";
    }

    static String code(ChatBlock block) {
        return switch (block) {
            case ChatBlock.Text text -> Objects.toString(text.tbCode(), "");
            case ChatBlock.Notice notice -> Objects.toString(notice.tbCode(), "");
            default -> "";
        };
    }
}
