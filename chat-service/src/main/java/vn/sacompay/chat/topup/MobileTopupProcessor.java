package vn.sacompay.chat.topup;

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
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.transfer.DraftActions;
import java.util.*;

/** Happy case: evidenced phone/amount -> catalog/provider/source -> form and reply. */
@Component
@RequiredArgsConstructor
public class MobileTopupProcessor {
    private static final String MISSING_PHONE_AND_AMOUNT =
            "Sami cần thêm thông tin:\n\n"
                    + "- Số điện thoại\n- Mệnh giá (VND)\n\n"
                    + "Quý khách có thể chụp ảnh, gửi ảnh hoặc dán thông tin nạp điện thoại "
                    + "vào khung chat để bổ sung.";
    private static final String MISSING_AMOUNT =
            "Sami đã nhận thông tin số điện thoại.\n\n"
                    + "Quý khách vui lòng cung cấp mệnh giá (VND) mong muốn nạp nhé.";
    private final BankingData banking;

    public ProcessedTurn process(
            String customerId,
            MessageRequest input,
            MobileTopupDraft previous,
            UnderstandResponse ai) {
        var accounts = banking.sources(customerId);
        boolean fresh =
                previous == null
                        || (AiContract.RELATION_NEW.equals(ai.relation())
                                && !AiContract.CHANGE_CORRECTION.equals(ai.change_type()));
        var draft =
                fresh
                        ? MobileTopupDraft.builder()
                                .draftId(Json.id())
                                .sourceAccount(
                                        accounts.isEmpty() ? null : accounts.getFirst().summary())
                                .build()
                        : previous.copy();
        {
            var fields = AiIntentMapper.topup(ai);
            if (!fields.phoneNumber().isEmpty())
                draft.phoneNumber(CandidateValues.phone(fields.phoneNumber(), input.getText(), ai));
            if (!fields.amount().isEmpty())
                draft.amount(CandidateValues.amount(fields.amount(), input.getText(), ai));
        }
        return resolve(customerId, draft, accounts);
    }

    public ProcessedTurn edit(String customerId, MobileTopupDraft previous, DraftChanges changes) {
        if (previous == null) throw ApiException.stale();
        DraftActions.validateChanges(changes, TaskType.TOPUP);
        var accounts = banking.sources(customerId);
        var draft = previous.copy();

        if (changes.getPhoneNumber() != null)
            draft.phoneNumber(PhoneNumbers.normalize(changes.getPhoneNumber()));
        if (changes.getAmount() != null) draft.amount(changes.getAmount());
        if (changes.getSourceAccountRef() != null)
            draft.sourceAccount(
                    accounts.stream()
                            .filter(a -> a.ref().equals(changes.getSourceAccountRef()))
                            .findFirst()
                            .map(a -> a.summary())
                            .orElse(null));

        return resolve(customerId, draft, accounts);
    }

    private ProcessedTurn resolve(
            String customerId, MobileTopupDraft draft, List<SourceAccountOption> accounts) {
        var catalog = banking.topupCatalog();
        draft.amountOptions(catalog.amounts())
                .defaultAmount(
                        catalog.defaultAmount() != null
                                        && catalog.amounts().contains(catalog.defaultAmount())
                                ? catalog.defaultAmount()
                                : null);
        if (draft.amount() != null && !catalog.amounts().contains(draft.amount()))
            draft.amount(null);
        var provider = PhoneNumbers.provider(draft.phoneNumber());
        var source =
                draft.sourceAccount() == null
                        ? null
                        : accounts.stream()
                                .filter(a -> a.ref().equals(draft.sourceAccount().ref()))
                                .findFirst()
                                .orElse(null);
        Long total = draft.amount() == null ? null : Math.addExact(draft.amount(), catalog.fee());
        draft.providerCode(provider == null ? null : provider.code())
                .providerName(provider == null ? null : provider.name())
                .fee(catalog.fee())
                .totalAmount(total)
                .sourceAccount(source == null ? null : source.summary());
        var form = MobileTopupForm.from(draft);
        var missing = form.missingFields();
        String policy = null;
        if (missing.isEmpty()) {
            var limits = banking.topupLimits(customerId);
            if (total > source.balance())
                policy = "Tài khoản không đủ số dư. Bạn hãy sửa mệnh giá hoặc nguồn tiền.";
            else if (draft.amount() > limits.perTransaction() || total > limits.remainingDaily())
                policy = "Mệnh giá vượt hạn mức nạp. Bạn hãy chọn mệnh giá nhỏ hơn.";
        }
        String reply = policy != null ? policy : question(missing);
        draft.status(
                missing.isEmpty() && policy == null
                        ? DraftStatus.PENDING_CONFIRM.name()
                        : DraftStatus.PENDING_INPUT.name());
        draft.progress().missingFields(missing).lastQuestion(reply);
        return new ProcessedTurn(draft, reply);
    }

    private static String question(List<String> missing) {
        if (missing.size() == 2
                && missing.contains(DraftField.PHONE_NUMBER)
                && missing.contains(DraftField.AMOUNT)) return MISSING_PHONE_AND_AMOUNT;
        if (missing.size() == 1 && missing.contains(DraftField.AMOUNT)) return MISSING_AMOUNT;
        if (missing.contains(DraftField.PHONE_NUMBER)) return "Bạn muốn nạp cho số điện thoại nào?";
        if (missing.contains(DraftField.PROVIDER_CODE))
            return "Đầu số này chưa được hỗ trợ. Bạn hãy nhập số khác.";
        if (missing.contains(DraftField.AMOUNT)) return "Bạn muốn nạp mệnh giá nào?";
        if (missing.contains(DraftField.SOURCE_ACCOUNT)) return "Bạn hãy chọn tài khoản nguồn.";
        return "Bạn kiểm tra thông tin trên phiếu nạp điện thoại nhé.";
    }
}
