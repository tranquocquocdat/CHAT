package vn.sacompay.chat.transfer;

import vn.sacompay.chat.generated.model.DraftChanges;
import vn.sacompay.chat.api.request.*;
import vn.sacompay.chat.model.TaskDraft;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.support.ChatProtocol;
import vn.sacompay.chat.topup.PhoneNumbers;

import java.util.Objects;

/** Draft action validation shared by turn persistence and task processing. */
public final class DraftActions {
    private DraftActions() {}

    public static void validateChanges(DraftChanges changes) {
        if (changes == null
                || (changes.getBankCode() == null
                        && changes.getAccountNo() == null
                        && changes.getAmount() == null
                        && changes.getReference() == null
                        && changes.getSourceAccountRef() == null
                        && changes.getPhoneNumber() == null))
            throw ApiException.bad("Thay đổi phiếu không hợp lệ.");
        if (changes.getAmount() != null
                && (changes.getAmount() <= 0 || changes.getAmount() > 999999999999L))
            throw ApiException.bad("Số tiền không hợp lệ.");
        validateText(changes.getBankCode(), 128, false);
        validateText(changes.getAccountNo(), 128, false);
        validateText(changes.getReference(), ChatProtocol.REFERENCE_LIMIT, true);
        validateText(changes.getSourceAccountRef(), 128, false);
        validateText(changes.getPhoneNumber(), 128, false);
        if (changes.getAccountNo() != null && !AccountIdentifier.valid(changes.getAccountNo()))
            throw ApiException.bad("Thông tin sửa phiếu không hợp lệ.");
        if (changes.getPhoneNumber() != null
                && PhoneNumbers.normalize(changes.getPhoneNumber()) == null)
            throw ApiException.bad("Số điện thoại không hợp lệ.");
    }

    public static void validateChanges(DraftChanges changes, TaskType task) {
        validateChanges(changes);
        if (task == TaskType.TOPUP
                ? changes.getBankCode() != null
                        || changes.getAccountNo() != null
                        || changes.getReference() != null
                : changes.getPhoneNumber() != null)
            throw ApiException.bad("Trường sửa không thuộc loại phiếu hiện tại.");
    }

    private static void validateText(String value, int max, boolean blankAllowed) {
        if (value != null && (value.length() > max || !blankAllowed && value.isBlank()))
            throw ApiException.bad("Thông tin sửa phiếu không hợp lệ.");
    }
}
