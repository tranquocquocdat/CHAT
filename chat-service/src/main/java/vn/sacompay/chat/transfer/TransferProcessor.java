package vn.sacompay.chat.transfer;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import vn.sacompay.chat.ai.AiClient;
import vn.sacompay.chat.ai.AiContract;
import vn.sacompay.chat.ai.dto.UnderstandResponse;
import vn.sacompay.chat.ai.dto.UnderstandResponse.Candidate;
import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.application.ProcessedTurn;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.media.VietQrDecoder;
import vn.sacompay.chat.message.ChatCopy;
import vn.sacompay.chat.model.Bank;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.support.ChatProtocol;
import vn.sacompay.chat.support.DraftField;
import vn.sacompay.chat.support.ErrorCode;
import vn.sacompay.chat.support.NoticeCode;
import vn.sacompay.chat.transfer.CandidateVerifier.Verified;

import java.util.*;

@Component
public class TransferProcessor {
    private final Fixtures fixtures;
    private final MessageService messageService;

    public TransferProcessor(Fixtures fixtures) {
        this(fixtures, null);
    }

    @Autowired
    public TransferProcessor(Fixtures fixtures, MessageService messageService) {
        this.fixtures = fixtures;
        this.messageService = messageService;
    }

    private String message(String code, String fallback) {
        if (messageService == null) return fallback;
        return messageService.getMessage(code, fallback);
    }

    public ProcessedTurn process(
            String owner,
            MessageRequest input,
            TransferDraft previous,
            VietQrDecoder.Decoded qr,
            AiClient.Answer answer) {
        TransferDraft draft = previous == null ? null : previous.copy();
        boolean corrected = false;
        List<ChatBlock> notices = new ArrayList<>();
        if (input.type() == MessageType.ACTION) return processAction(owner, input, draft, notices);
        String text = Objects.toString(input.text(), "");
        if (answer != null && answer.failed()) {
            String errorCode =
                    input.image() == null
                            ? NoticeCode.TB_94
                            : Set.of(
                                                    ErrorCode.AI_BAD_REQUEST,
                                                    ErrorCode.AI_UNAUTHORIZED,
                                                    ErrorCode.AI_OUTPUT_INVALID)
                                            .contains(answer.error())
                                    ? NoticeCode.TB_94
                                    : ErrorCode.AI_IMAGE_TOO_LARGE.equals(answer.error())
                                            ? NoticeCode.TB_07
                                            : NoticeCode.TB_12;
            var copy = ChatCopy.notice(errorCode, ChatProtocol.LEVEL_WARNING);
            ChatBlock warning =
                    new ChatBlock.Notice(
                            copy.content(), copy.tbCode(), answer.error(), copy.level());
            notices.add(warning);
            if (qr == null) return renderDraft(draft, notices);
        }
        UnderstandResponse output = answer == null || answer.failed() ? null : answer.body();
        boolean imageAttack =
                output != null
                        && output.promptAttack()
                        && (output.safety() != null
                                && AiContract.SOURCE_IMAGE.equals(output.safety().location()));
        if (output != null && output.promptAttack() && !imageAttack) {
            notices.add(
                    notice(
                            "UNSAFE_INPUT",
                            "Không thể xử lý nội dung này. Hãy nhập lại yêu cầu chuyển tiền."));
            return renderDraft(draft, notices);
        }
        if (output != null
                && input.image() != null
                && qr == null
                && Set.of(AiContract.IMAGE_TIMEOUT, AiContract.IMAGE_ERROR)
                        .contains(output.imageStatus())) {
            notices.add(ChatCopy.notice(NoticeCode.TB_12, ChatProtocol.LEVEL_WARNING));
            return renderDraft(draft, notices);
        }
        Set<String> rejected =
                draft != null && qr == null && output != null
                        ? Objections.detect(text, output)
                        : Set.of();
        if (!rejected.isEmpty()) {
            var updatedFields = output.fields();
            for (String field : rejected) {
                String oldValue =
                        switch (field) {
                            case DraftField.BANK -> Objects.toString(draft.bankCode(), "");
                            case DraftField.ACCOUNT_NO -> Objects.toString(draft.account(), "");
                            case DraftField.REFERENCE -> Objects.toString(draft.reference(), "");
                            case DraftField.AMOUNT -> Objects.toString(draft.amount(), "");
                            default -> "";
                        };
                var candidates = output.candidates(field);
                if (!candidates.isEmpty()) {
                    List<Candidate<?>> kept = new ArrayList<>();
                    for (Candidate<?> c : candidates) {
                        String value =
                                field.equals(DraftField.BANK)
                                        ? Objects.toString(fixtures.bankCode(c.textValue()), "")
                                        : c.textValue();
                        if (!oldValue.equals(value)
                                && !Objections.rejectedMention(
                                        text, field, Objects.toString(c.evidence(), "")))
                            kept.add(c);
                    }
                    updatedFields = updatedFields.with(field, List.copyOf(kept));
                }
            }
            output = output.withFields(updatedFields);
            Objections.clear(draft, rejected);
        }
        boolean transfer =
                !rejected.isEmpty()
                        || qr != null
                        || (output != null
                                && Objects.toString(output.intent(), "")
                                        .equals(AiContract.INTENT_TRANSFER));
        if (!transfer) {
            if (notices.isEmpty()) {
                notices.add(
                        ChatCopy.text(input.image() != null ? NoticeCode.TB_10 : NoticeCode.TB_91));
            }
            var shown = renderDraft(draft, notices);
            return new ProcessedTurn(shown.draft(), ChatPhase.CHAT, shown.blocks());
        }
        if (rejected.isEmpty()
                && qr == null
                && output != null
                && (Objects.toString(output.relation(), "").equals(AiContract.RELATION_OTHER)
                        || Objects.toString(output.change_type(), "")
                                .equals(AiContract.CHANGE_NONE)))
            return renderDraft(draft, notices);
        if (output != null
                && Objects.toString(output.change_type(), "").equals(AiContract.CHANGE_CANCEL)) {
            if (CancellationIntent.matches(text)) {
                return new ProcessedTurn(
                        null,
                        ChatPhase.CHAT,
                        new ArrayList<>(List.of(ChatCopy.text(NoticeCode.TB_34))),
                        true);
            }
            return renderDraft(draft, notices);
        }
        if (draft == null
                || rejected.isEmpty()
                        && output != null
                        && (Objects.toString(output.relation(), "").equals(AiContract.RELATION_NEW)
                                || Objects.toString(output.change_type(), "")
                                        .equals(AiContract.CHANGE_NEW_RECIPIENT))
                || qr != null && DraftStatus.PENDING_CONFIRM.name().equals(draft.status())) {
            draft = TransferDraft.create();
        }
        if (qr != null) {
            draft.bank(bank(qr.bank()));
            draft.account(qr.account());
            draft.beneficiaryName(null);
            draft.options(List.of());
            draft.optionField(null);
            draft.candidateChoices(CandidateChoices.empty());
            draft.origin("qr");
            if (qr.amount() != null) {
                draft.amount(qr.amount());
            }
            if (qr.reference() != null) {
                draft.reference(qr.reference());
            }
        }
        if (output != null) {
            var evidenceOutput = output;
            if (input.image() == null || imageAttack)
                evidenceOutput = evidenceOutput.withoutImage();
            Verified
                    bankField =
                            CandidateVerifier.verify(
                                    fixtures,
                                    output.candidates(DraftField.BANK),
                                    text,
                                    evidenceOutput,
                                    DraftField.BANK,
                                    notices),
                    accountField =
                            CandidateVerifier.verify(
                                    fixtures,
                                    output.candidates(DraftField.ACCOUNT_NO),
                                    text,
                                    evidenceOutput,
                                    DraftField.ACCOUNT_NO,
                                    notices),
                    referenceField =
                            CandidateVerifier.verify(
                                    fixtures,
                                    output.candidates(DraftField.REFERENCE),
                                    text,
                                    evidenceOutput,
                                    DraftField.REFERENCE,
                                    notices),
                    amountField =
                            CandidateVerifier.verify(
                                    fixtures,
                                    output.candidates(DraftField.AMOUNT),
                                    text,
                                    evidenceOutput,
                                    DraftField.AMOUNT,
                                    notices);
            String bank = bankField.value(),
                    account = accountField.value(),
                    reference = referenceField.value(),
                    amount = amountField.value();
            if (bank != null || account != null || reference != null || amount != null) {
                draft.clarifyCorrection(false);
                if (Objects.toString(output.change_type(), "").equals(AiContract.CHANGE_CORRECTION))
                    corrected = true;
            }
            for (String field :
                    List.of(DraftField.BANK, DraftField.ACCOUNT_NO, DraftField.AMOUNT)) {
                Verified candidate =
                        switch (field) {
                            case DraftField.BANK -> bankField;
                            case DraftField.ACCOUNT_NO -> accountField;
                            default -> amountField;
                        };
                if ((qr == null || field.equals(DraftField.AMOUNT))
                        && (candidate.ambiguous() || candidate.value() != null))
                    DraftChoices.update(draft, field, candidate.choices());
            }
            if (amountField.ambiguous()) draft.amount(null);
            if (referenceField.ambiguous()) draft.reference(null);
            if (qr == null) {
                if ((bank != null
                                || account != null
                                || bankField.ambiguous()
                                || accountField.ambiguous())
                        && draft.optionField() == null) draft.options(List.of());
                if (bank == null
                        && notices.stream()
                                .anyMatch(
                                        n ->
                                                NoticeCode.DEMO_UNSUPPORTED_BANK.equals(
                                                        DraftPresenter.code(n)))) {
                    draft.bank(null);
                    draft.beneficiaryName(null);
                }
                if (bankField.ambiguous()) {
                    draft.bank(null);
                    draft.beneficiaryName(null);
                }
                if (accountField.ambiguous()) {
                    draft.account(null);
                    draft.beneficiaryName(null);
                }
                if (bank != null) {
                    draft.bank(bank(bank));
                    draft.beneficiaryName(null);
                    draft.origin(AiContract.SOURCE_TEXT);
                }
                if (account != null) {
                    draft.account(account);
                    draft.beneficiaryName(null);
                    draft.origin(AiContract.SOURCE_TEXT);
                }
            }
            if (reference != null) {
                draft.reference(reference);
                draft.askReference(false);
            }
            if (amount != null) {
                long value = Long.parseLong(amount);
                if (qr != null && qr.amount() != null && qr.amount() != value) {
                    draft.amount(null);
                    draft.amountConflict(true);
                    notices.add(
                            notice(
                                    "AMOUNT_CONFLICT",
                                    "Số tiền trong ảnh và tin nhắn khác nhau. Bạn hãy nhập lại số tiền muốn chuyển."));
                } else {
                    draft.amount(value);
                    draft.amountConflict(false);
                }
            }
            if (rejected.isEmpty()
                    && qr == null
                    && output.candidates(DraftField.BANK).size() == 0
                    && output.candidates(DraftField.ACCOUNT_NO).size() == 0
                    && fixtures.mentionsSavedAlias(text)) {
                List<Fixtures.Recipient> choices = fixtures.matchingRecipients(owner, text);
                if (choices.size() == 1) {
                    setRecipient(draft, choices.getFirst());
                    draft.origin(DraftField.BENEFICIARY);
                } else if (choices.isEmpty())
                    notices.add(
                            ChatCopy.notice(
                                    NoticeCode.DEMO_CONTACT_NOT_FOUND, ChatProtocol.LEVEL_INFO));
                else if (choices.size() > 1) {
                    List<DraftOption> options = new ArrayList<>();
                    for (Fixtures.Recipient r : choices) {
                        options.add(
                                new DraftOption(
                                        Json.id(),
                                        r.name(),
                                        fixtures.bankName(r.bank()) + " • " + r.account(),
                                        null,
                                        r.bank(),
                                        r.account(),
                                        r.name()));
                    }
                    draft.options(List.copyOf(options));

                    draft.optionField(null);
                    draft.bank(null);
                    draft.account(null);
                    draft.beneficiaryName(null);
                }
            }
            if (input.image() != null && qr == null) {
                String status = output.imageStatus();
                if (!status.equals(AiContract.IMAGE_OK))
                    notices.add(
                            notice(
                                    ErrorCode.IMAGE_UNREADABLE,
                                    "Ảnh chưa cung cấp thông tin chuyển tiền đã kiểm chứng. Bạn có thể gửi VietQR rõ nét."));
            }
        }
        resolveRecipient(owner, draft, notices);
        return finish(owner, draft, notices, corrected);
    }

    private ProcessedTurn processAction(
            String owner, MessageRequest input, TransferDraft draft, List<ChatBlock> notices) {
        ActionInput action = input.action();
        DraftActions.validateAction(draft, action);
        if (action.effectiveType() == ActionType.EDIT_DRAFT) {
            DraftChanges changes = action.changes();
            draft.clarifyCorrection(false);
            if (changes.reference() != null) draft.askReference(false);
            if (changes.bankCode() != null) {
                String code = fixtures.bankCode(changes.bankCode());
                if (code == null)
                    throw ApiException.bad(
                            message("error.bank_unsupported", "Ngân hàng không được hỗ trợ"));
                draft.bank(bank(code));
                draft.beneficiaryName(null);
            }
            if (changes.accountNo() != null) {
                draft.account(changes.accountNo());
                draft.beneficiaryName(null);
            }
            if (changes.amount() != null) {
                draft.amount(changes.amount());
                draft.amountConflict(false);
            }
            if (changes.reference() != null) draft.reference(changes.reference());
            if (changes.sourceAccountRef() != null) {
                var account = fixtures.source(owner, changes.sourceAccountRef());
                if (account == null)
                    throw ApiException.bad(
                            message(
                                    "error.source_account_invalid",
                                    "Tài khoản nguồn không hợp lệ"));
                draft.sourceAccount(account.summary());
            }
            if (changes.bankCode() != null) DraftChoices.update(draft, DraftField.BANK, List.of());
            if (changes.accountNo() != null)
                DraftChoices.update(draft, DraftField.ACCOUNT_NO, List.of());
            if (changes.amount() != null) DraftChoices.update(draft, DraftField.AMOUNT, List.of());
            if (changes.bankCode() != null || changes.accountNo() != null) {
                draft.origin(AiContract.SOURCE_TEXT);
                draft.clearOptions();
            }
            resolveRecipient(owner, draft, notices);
            return finish(owner, draft, notices, true);
        }
        String field = draft.optionField();
        DraftOption option =
                draft.options().stream()
                        .filter(o -> Objects.equals(action.optionRef(), o.ref()))
                        .findFirst()
                        .orElseThrow(ApiException::stale);
        if (field == null) {
            setRecipient(
                    draft, new Fixtures.Recipient(option.bank(), option.account(), option.name()));
            draft.origin(DraftField.BENEFICIARY);
        } else {
            switch (field) {
                case DraftField.BANK -> {
                    draft.bank(bank(option.value()));
                    draft.beneficiaryName(null);
                }
                case DraftField.ACCOUNT_NO -> {
                    draft.account(option.value());
                    draft.beneficiaryName(null);
                }
                case DraftField.AMOUNT -> {
                    draft.amount(Long.parseLong(option.value()));
                    draft.amountConflict(false);
                }
                default -> throw ApiException.stale();
            }
            DraftChoices.update(draft, field, List.of());
        }
        draft.clearOptions();
        resolveRecipient(owner, draft, notices);
        return finish(owner, draft, notices, false);
    }

    ProcessedTurn finish(String owner, TransferDraft draft, List<ChatBlock> notices) {
        return finish(owner, draft, notices, false);
    }

    private ProcessedTurn finish(
            String owner, TransferDraft draft, List<ChatBlock> notices, boolean corrected) {
        if (draft != null
                && DraftStatus.RISK.name().equals(DraftPolicy.evaluate(owner, draft, fixtures)))
            return new ProcessedTurn(
                    null,
                    ChatPhase.CHAT,
                    List.of(ChatCopy.notice(NoticeCode.TB_NEW_SAFE, ChatProtocol.LEVEL_DANGER)),
                    true);
        return renderDraft(draft, notices, corrected);
    }

    void resolveRecipient(String owner, TransferDraft draft, List<ChatBlock> notices) {
        if (draft.bank() != null && draft.account() != null) {
            Fixtures.Recipient recipient = fixtures.lookup(draft.bankCode(), draft.account());
            if (recipient != null) {
                draft.beneficiaryName(recipient.name());
                draft.recipientInContacts(
                        fixtures.isSaved(owner, recipient.bank(), recipient.account()));
                if (draft.optionField() == null) draft.options(List.of());
            } else draft.beneficiaryName(null);
        }
    }

    TransferDraft newDraft() {
        return TransferDraft.create();
    }

    Bank bank(String code) {
        return new Bank(code, Objects.toString(fixtures.bankName(code), code));
    }

    void setRecipient(TransferDraft draft, Fixtures.Recipient recipient) {
        draft.bank(bank(recipient.bank()));
        draft.account(recipient.account());
        draft.beneficiaryName(recipient.name());
    }

    public static ChatBlock.Notice notice(String code, String text) {
        return new ChatBlock.Notice(text, null, code, null);
    }

    private ProcessedTurn renderDraft(TransferDraft draft, List<ChatBlock> blocks) {
        return renderDraft(draft, blocks, false);
    }

    private ProcessedTurn renderDraft(
            TransferDraft draft, List<ChatBlock> blocks, boolean corrected) {
        if (draft != null) DraftChoices.prepare(draft, fixtures);
        return DraftPresenter.present(draft, blocks, corrected);
    }

    public ProcessedTurn render(TransferDraft draft, List<ChatBlock> blocks) {
        return renderDraft(draft == null ? null : draft.copy(), blocks);
    }
}
