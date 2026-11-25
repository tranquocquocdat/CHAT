package vn.sacompay.chat.transfer;

import vn.sacompay.chat.api.dto.ChatBlock;
import vn.sacompay.chat.application.ProcessedTurn;
import vn.sacompay.chat.demo.DemoDefaults;
import vn.sacompay.chat.message.ChatCopy;
import vn.sacompay.chat.model.FieldStates;
import vn.sacompay.chat.support.ChatPhase;
import vn.sacompay.chat.support.ChatProtocol;
import vn.sacompay.chat.support.DraftField;
import vn.sacompay.chat.support.DraftStatus;
import vn.sacompay.chat.support.NoticeCode;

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
                        : content.substring(
                                0, Math.min(content.length(), ChatProtocol.REFERENCE_LIMIT)));
        if (draft.askReference()) draft.reference(null);

        List<String> missing = new ArrayList<>();
        if (draft.bank() == null) missing.add(DraftField.BANK);
        if (draft.account() == null) missing.add(DraftField.ACCOUNT_NO);
        if (draft.amount() == null || draft.amount() <= 0) missing.add(DraftField.AMOUNT);
        boolean lookupFailed =
                draft.bank() != null && draft.account() != null && draft.beneficiaryName() == null;
        if (lookupFailed) missing.add(DraftField.BENEFICIARY_NAME);
        if (draft.askReference()) missing.add(DraftField.REFERENCE);
        if (draft.sourceAccount() == null
                || draft.sourceAccount().ref() == null
                || draft.sourceAccount().display() == null) missing.add(DraftField.SOURCE_ACCOUNT);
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
                        DraftField.BANK,
                        DraftField.ACCOUNT_NO,
                        DraftField.BENEFICIARY_NAME,
                        DraftField.AMOUNT,
                        DraftField.SOURCE_ACCOUNT,
                        DraftField.REFERENCE))
            states =
                    states.with(
                            field,
                            field.equals(DraftField.BENEFICIARY_NAME)
                                    ? draft.beneficiaryName() == null
                                            ? ChatProtocol.STATE_MISSING
                                            : ChatProtocol.STATE_VERIFIED
                                    : missing.contains(field)
                                            ? ChatProtocol.STATE_MISSING
                                            : ChatProtocol.STATE_FILLED);
        if (lookupFailed)
            states =
                    states.with(DraftField.BANK, ChatProtocol.STATE_ERROR)
                            .with(DraftField.ACCOUNT_NO, ChatProtocol.STATE_ERROR)
                            .with(DraftField.BENEFICIARY_NAME, ChatProtocol.STATE_ERROR);
        if (draft.amountConflict())
            states = states.with(DraftField.AMOUNT, ChatProtocol.STATE_ERROR);
        if (policyError)
            states =
                    states.with(
                            Objects.toString(draft.progress().policyField(), DraftField.AMOUNT),
                            ChatProtocol.STATE_ERROR);
        if (selection)
            states =
                    states.with(
                            Objects.toString(draft.optionField(), DraftField.BENEFICIARY_NAME),
                            ChatProtocol.STATE_WARNING);
        draft.progress().phase(phase).missingFields(List.copyOf(missing)).fieldStates(states);
        draft.status(ready ? DraftStatus.PENDING_CONFIRM.name() : DraftStatus.PENDING_INPUT.name());

        String code = questionCode(draft, missing, lookupFailed, selection, policyError);
        draft.progress().lastQuestion(ChatCopy.text(code).content());
        String mainCode =
                incoming.stream()
                        .map(DraftPresenter::code)
                        .filter(
                                c ->
                                        Set.of(
                                                        NoticeCode.TB_91,
                                                        NoticeCode.TB_94,
                                                        NoticeCode.TB_12,
                                                        NoticeCode.TB_10)
                                                .contains(c))
                        .findFirst()
                        .orElse(code);
        List<ChatBlock> blocks = new ArrayList<>();
        blocks.add(ChatCopy.text(mainCode));
        if (Boolean.FALSE.equals(draft.recipientInContacts()) && draft.beneficiaryName() != null)
            blocks.add(ChatCopy.notice(NoticeCode.TB_NEW_ACC_1, ChatProtocol.LEVEL_WARNING));
        if (corrected) blocks.add(ChatCopy.notice(NoticeCode.TB_26, ChatProtocol.LEVEL_INFO));
        incoming.stream()
                .filter(item -> !Objects.equals(code(item), mainCode))
                .forEach(blocks::add);
        blocks.add(ChatBlock.draft(draft));
        if (selection)
            blocks.add(
                    new ChatBlock.Options(
                            draft.draftId(),
                            draft.version(),
                            Objects.toString(draft.optionField(), DraftField.BENEFICIARY_NAME),
                            draft.options().stream()
                                    .map(o -> new ChatBlock.Option(o.ref(), o.label(), o.detail()))
                                    .toList()));
        if (code.equals(NoticeCode.DEMO_ASK_AMOUNT))
            blocks.add(
                    new ChatBlock.AmountSuggestions(
                            draft.draftId(), draft.version(), DemoDefaults.TRANSFER_AMOUNTS, null));
        return new ProcessedTurn(draft.copy(), phase, List.copyOf(blocks));
    }

    private static String questionCode(
            TransferDraft draft,
            List<String> missing,
            boolean lookupFailed,
            boolean selection,
            boolean policyError) {
        if (draft.clarifyCorrection()) return NoticeCode.DEMO_CLARIFY_CORRECTION;
        if (selection)
            return draft.optionField() == null ? NoticeCode.TB_93 : NoticeCode.DEMO_CHOOSE_VALUE;
        if (draft.amountConflict()) return NoticeCode.TB_31;
        if (policyError) return draft.progress().policyCode();
        if (missing.contains(DraftField.BANK)) return NoticeCode.TB_08;
        if (missing.contains(DraftField.ACCOUNT_NO)) return NoticeCode.DEMO_ASK_ACCOUNT;
        if (lookupFailed) return NoticeCode.DEMO_LOOKUP_NOT_FOUND;
        if (missing.contains(DraftField.AMOUNT)) return NoticeCode.DEMO_ASK_AMOUNT;
        if (missing.contains(DraftField.REFERENCE)) return NoticeCode.DEMO_ASK_REFERENCE;
        if (missing.contains(DraftField.SOURCE_ACCOUNT)) return NoticeCode.DEMO_SOURCE_UNAVAILABLE;
        return "qr".equals(draft.origin())
                ? NoticeCode.TB_02
                : DraftField.BENEFICIARY.equals(draft.origin())
                        ? NoticeCode.TB_03
                        : NoticeCode.TB_36;
    }

    static String code(ChatBlock block) {
        return switch (block) {
            case ChatBlock.Text text -> Objects.toString(text.tbCode(), "");
            case ChatBlock.Notice notice -> Objects.toString(notice.tbCode(), "");
            default -> "";
        };
    }
}
