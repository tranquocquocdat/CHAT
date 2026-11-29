package vn.sacompay.chat.topup;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.sacompay.chat.ai.*;
import vn.sacompay.chat.ai.dto.UnderstandResponse;
import vn.sacompay.chat.api.dto.MessageRequest;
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
    private final BankingData banking;

    public ProcessedTurn process(
            String owner, MessageRequest input, MobileTopupDraft previous, UnderstandResponse ai) {
        boolean edit = input.type() == MessageType.ACTION;
        if (edit) DraftActions.validateAction(previous, input.action());
        var accounts = banking.sources(owner);
        boolean fresh =
                previous == null
                        || (!edit
                                && AiContract.RELATION_NEW.equals(ai.relation())
                                && !AiContract.CHANGE_CORRECTION.equals(ai.change_type()));
        var draft =
                fresh
                        ? MobileTopupDraft.builder()
                                .draftId(Json.id())
                                .sourceAccount(
                                        accounts.isEmpty() ? null : accounts.getFirst().summary())
                                .build()
                        : previous.copy();
        if (edit) {
            var changes = input.action().changes();
            if (changes.phoneNumber() != null)
                draft.phoneNumber(PhoneNumbers.normalize(changes.phoneNumber()));
            if (changes.amount() != null) draft.amount(changes.amount());
            if (changes.sourceAccountRef() != null)
                draft.sourceAccount(
                        accounts.stream()
                                .filter(a -> a.ref().equals(changes.sourceAccountRef()))
                                .findFirst()
                                .map(a -> a.summary())
                                .orElse(null));
        } else {
            var fields = AiIntentMapper.topup(ai);
            if (!fields.phoneNumber().isEmpty())
                draft.phoneNumber(CandidateValues.phone(fields.phoneNumber(), input.text(), ai));
            if (!fields.amount().isEmpty())
                draft.amount(CandidateValues.amount(fields.amount(), input.text(), ai));
        }
        var catalog = banking.topupCatalog();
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
            var limits = banking.topupLimits(owner);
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
        if (missing.contains(DraftField.PHONE_NUMBER)) return "Bạn muốn nạp cho số điện thoại nào?";
        if (missing.contains(DraftField.PROVIDER_CODE))
            return "Đầu số này chưa được hỗ trợ. Bạn hãy nhập số khác.";
        if (missing.contains(DraftField.AMOUNT)) return "Bạn muốn nạp mệnh giá nào?";
        if (missing.contains(DraftField.SOURCE_ACCOUNT)) return "Bạn hãy chọn tài khoản nguồn.";
        return "Bạn kiểm tra thông tin trên phiếu nạp điện thoại nhé.";
    }
}
