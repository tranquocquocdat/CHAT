package vn.sacompay.chat.transfer;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.sacompay.chat.ai.*;
import vn.sacompay.chat.ai.dto.UnderstandResponse;
import vn.sacompay.chat.generated.model.MessageRequest;
import vn.sacompay.chat.generated.model.DraftChanges;
import vn.sacompay.chat.model.SourceAccountOption;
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
    private static final String AMOUNT_QUESTION =
            "Quý khách cung cấp số tiền cần chuyển cho %s tại %s nhé.";
    private final BankingData banking;

    public ProcessedTurn process(
            String customerId,
            MessageRequest input,
            TransferDraft previous,
            UnderstandResponse ai) {
        java.util.List<vn.sacompay.chat.banking.Recipient> recipients = java.util.List.of();
        boolean fresh =
                previous == null
                        || (AiContract.RELATION_NEW.equals(ai.relation())
                                && !AiContract.CHANGE_CORRECTION.equals(ai.change_type()));
        var accounts = banking.sources(customerId);
        var draft =
                fresh
                        ? TransferDraft.builder()
                                .draftId(Json.id())
                                .sourceAccount(
                                        accounts.isEmpty() ? null : accounts.getFirst().summary())
                                .build()
                        : previous.copy();
        {
            applyAi(draft, input, ai);
            if (draft.bank() == null && draft.account() == null) {
                recipients =
                        banking.matchingRecipients(
                                customerId, Objects.toString(input.getText(), ""));
                if (recipients.size() == 1) {
                    var recipient = recipients.getFirst();
                    draft.bank(bank(recipient.bank())).account(recipient.account());
                }
            }
        }
        return resolve(customerId, draft, accounts, recipients);
    }

    public ProcessedTurn edit(String customerId, TransferDraft previous, DraftChanges changes) {
        if (previous == null) throw ApiException.stale();
        DraftActions.validateChanges(changes, TaskType.TRANSFER);
        var accounts = banking.sources(customerId);
        var draft = previous.copy();

        if (changes.getBankCode() != null)
            draft.bank(bank(banking.bankCode(changes.getBankCode())));
        if (changes.getAccountNo() != null) draft.account(changes.getAccountNo());
        if (changes.getAmount() != null) draft.amount(changes.getAmount());
        if (changes.getReference() != null) draft.reference(changes.getReference());
        if (changes.getSourceAccountRef() != null)
            draft.sourceAccount(
                    accounts.stream()
                            .filter(a -> a.ref().equals(changes.getSourceAccountRef()))
                            .findFirst()
                            .map(a -> a.summary())
                            .orElse(null));

        return resolve(customerId, draft, accounts, List.of());
    }

    private ProcessedTurn resolve(
            String customerId,
            TransferDraft draft,
            List<SourceAccountOption> accounts,
            List<vn.sacompay.chat.banking.Recipient> recipients) {
        draft.reference(content(draft.reference()));
        draft.beneficiaryOptions(
                BeneficiaryOptions.forDraft(banking, customerId, draft, recipients));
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
                    || draft.amount() > banking.dailyLimit() - banking.dailyUsed(customerId))
                policy = "Số tiền vượt hạn mức. Bạn hãy sửa số tiền.";
            else if (draft.amount() > source.balance())
                policy = "Tài khoản không đủ số dư. Bạn hãy sửa số tiền hoặc nguồn tiền.";
        }
        String reply = policy != null ? policy : question(missing, draft);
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
                input.getImage() != null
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
                draft.bank(bank(CandidateValues.bank(fields.bank(), input.getText(), ai, banking)));
            if (!fields.accountNo().isEmpty())
                draft.account(CandidateValues.account(fields.accountNo(), input.getText(), ai));
        }
        if ((qr == null || qr.amount() == null) && !fields.amount().isEmpty())
            draft.amount(CandidateValues.amount(fields.amount(), input.getText(), ai));
        if ((qr == null || qr.reference() == null) && !fields.reference().isEmpty())
            draft.reference(CandidateValues.reference(fields.reference(), input.getText(), ai));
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

    private static String question(List<String> missing, TransferDraft draft) {
        if (TransferForm.missingAllTransferDetails(missing))
            return "Sami cần thêm thông tin:\n"
                    + "- Số tiền cần chuyển\n"
                    + "- Số tài khoản thụ hưởng\n"
                    + "- Tên ngân hàng thụ hưởng\n\n"
                    + "Quý khách có thể chụp ảnh, gửi ảnh hoặc dán thông tin chuyển tiền vào khung chat để bổ sung.";
        if (missing.contains(DraftField.BANK)) return "Bạn muốn chuyển đến ngân hàng nào?";
        if (missing.contains(DraftField.ACCOUNT_NO))
            return "Bạn cho biết số tài khoản người nhận nhé.";
        if (missing.contains(DraftField.BENEFICIARY_NAME))
            return "Chưa tra được tên người nhận. Bạn hãy kiểm tra ngân hàng và số tài khoản.";
        if (missing.contains(DraftField.AMOUNT))
            return AMOUNT_QUESTION.formatted(draft.account(), draft.bank().name());
        if (missing.contains(DraftField.SOURCE_ACCOUNT)) return "Bạn hãy chọn tài khoản nguồn.";
        return "Bạn kiểm tra thông tin trên phiếu chuyển tiền nhé.";
    }
}
