package vn.sacompay.chat.transfer;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.sacompay.chat.ai.*;
import vn.sacompay.chat.ai.dto.UnderstandResponse;
import vn.sacompay.chat.api.dto.MessageRequest;
import vn.sacompay.chat.application.ProcessedTurn;
import vn.sacompay.chat.banking.BankingData;
import vn.sacompay.chat.support.TextValues;
import vn.sacompay.chat.model.Bank;
import vn.sacompay.chat.support.*;
import java.text.Normalizer;
import java.util.*;

/** Happy case: verified AI fields -> banking lookup -> form -> plain reply. */
@Component
@RequiredArgsConstructor
public class TransferProcessor {
    private static final String DEFAULT_CONTENT = "Chuyen tien Sami";
    private final BankingData banking;

    public ProcessedTurn process(
            String owner, MessageRequest input, TransferDraft previous, UnderstandResponse ai) {
        boolean edit = input.type() == MessageType.ACTION;
        if (edit) DraftActions.validateAction(previous, input.action());
        boolean fresh =
                previous == null
                        || (!edit
                                && AiContract.RELATION_NEW.equals(ai.relation())
                                && !AiContract.CHANGE_CORRECTION.equals(ai.change_type()));
        var accounts = banking.sources(owner);
        var draft =
                fresh
                        ? TransferDraft.builder()
                                .draftId(Json.id())
                                .sourceAccount(
                                        accounts.isEmpty() ? null : accounts.getFirst().summary())
                                .build()
                        : previous.copy();
        if (edit) {
            var changes = input.action().changes();
            if (changes.bankCode() != null) draft.bank(bank(banking.bankCode(changes.bankCode())));
            if (changes.accountNo() != null) draft.account(changes.accountNo());
            if (changes.amount() != null) draft.amount(changes.amount());
            if (changes.reference() != null) draft.reference(changes.reference());
            if (changes.sourceAccountRef() != null)
                draft.sourceAccount(
                        accounts.stream()
                                .filter(a -> a.ref().equals(changes.sourceAccountRef()))
                                .findFirst()
                                .map(a -> a.summary())
                                .orElse(null));
        } else {
            applyAi(draft, input, ai);
            if (draft.bank() == null && draft.account() == null) {
                var recipients =
                        banking.matchingRecipients(owner, Objects.toString(input.text(), ""));
                if (recipients.size() == 1) {
                    var recipient = recipients.getFirst();
                    draft.bank(bank(recipient.bank())).account(recipient.account());
                }
            }
        }
        draft.reference(content(draft.reference()));
        draft.beneficiaryName(null);
        if (draft.bank() != null && draft.account() != null) {
            var official = banking.lookup(draft.bankCode(), draft.account());
            if (official != null) draft.beneficiaryName(official.name());
        }
        var source =
                draft.sourceAccount() == null
                        ? null
                        : accounts.stream()
                                .filter(a -> a.ref().equals(draft.sourceAccount().ref()))
                                .findFirst()
                                .orElse(null);
        draft.sourceAccount(source == null ? null : source.summary());
        var form = TransferForm.from(draft);
        var missing = form.missingFields();
        String policy = null;
        if (missing.isEmpty()) {
            if (source == null)
                policy = "Tài khoản nguồn không khả dụng. Bạn hãy chọn tài khoản khác.";
            else if (draft.amount() < banking.minimumAmount())
                policy = "Số tiền thấp hơn mức tối thiểu. Bạn hãy sửa số tiền.";
            else if (draft.amount() > banking.perTransferLimit()
                    || draft.amount() > banking.dailyLimit() - banking.dailyUsed(owner))
                policy = "Số tiền vượt hạn mức. Bạn hãy sửa số tiền.";
            else if (draft.amount() > source.balance())
                policy = "Tài khoản không đủ số dư. Bạn hãy sửa số tiền hoặc nguồn tiền.";
        }
        String reply = policy != null ? policy : question(missing);
        draft.status(
                missing.isEmpty() && policy == null
                        ? DraftStatus.PENDING_CONFIRM.name()
                        : DraftStatus.PENDING_INPUT.name());
        draft.progress().missingFields(missing).lastQuestion(reply);
        return new ProcessedTurn(draft, reply);
    }

    private void applyAi(TransferDraft draft, MessageRequest input, UnderstandResponse ai) {
        var fields = AiIntentMapper.transfer(ai);
        var image = ai.image();
        var qr =
                input.image() != null
                                && image != null
                                && AiContract.IMAGE_OK.equals(image.status())
                                && AiContract.QR_DECODED.equals(image.qrStatus())
                        ? image.qrTransfer()
                        : null;
        if (qr != null) {
            draft.bank(bank(banking.bankCode(qr.bankBin())));
            draft.account(AccountIdentifier.valid(qr.accountNo()) ? qr.accountNo() : null);
            draft.amount(qr.amount() != null && qr.amount() > 0 ? qr.amount() : null);
            draft.reference(qr.reference());
        } else {
            if (!fields.bank().isEmpty())
                draft.bank(bank(CandidateValues.bank(fields.bank(), input.text(), ai, banking)));
            if (!fields.accountNo().isEmpty())
                draft.account(CandidateValues.account(fields.accountNo(), input.text(), ai));
        }
        if ((qr == null || qr.amount() == null) && !fields.amount().isEmpty())
            draft.amount(CandidateValues.amount(fields.amount(), input.text(), ai));
        if ((qr == null || qr.reference() == null) && !fields.reference().isEmpty())
            draft.reference(CandidateValues.reference(fields.reference(), input.text(), ai));
    }

    private Bank bank(String code) {
        return code == null ? null : new Bank(code, banking.bankName(code));
    }

    private static String content(String value) {
        String clean =
                Normalizer.normalize(Objects.toString(value, ""), Normalizer.Form.NFD)
                        .replaceAll("\\p{M}", "")
                        .replace('đ', 'd')
                        .replace('Đ', 'D')
                        .replaceAll("[^A-Za-z0-9 .,/_-]", " ")
                        .replaceAll("\\s+", " ")
                        .strip();
        return clean.isBlank()
                ? DEFAULT_CONTENT
                : clean.substring(0, Math.min(clean.length(), ChatProtocol.REFERENCE_LIMIT));
    }

    private static String question(List<String> missing) {
        if (missing.contains(DraftField.BANK)) return "Bạn muốn chuyển đến ngân hàng nào?";
        if (missing.contains(DraftField.ACCOUNT_NO))
            return "Bạn cho biết số tài khoản người nhận nhé.";
        if (missing.contains(DraftField.BENEFICIARY_NAME))
            return "Chưa tra được tên người nhận. Bạn hãy kiểm tra ngân hàng và số tài khoản.";
        if (missing.contains(DraftField.AMOUNT)) return "Bạn muốn chuyển bao nhiêu?";
        if (missing.contains(DraftField.SOURCE_ACCOUNT)) return "Bạn hãy chọn tài khoản nguồn.";
        return "Bạn kiểm tra thông tin trên phiếu chuyển tiền nhé.";
    }
}
