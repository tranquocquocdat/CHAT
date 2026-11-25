package vn.sacompay.chat.transfer;

import vn.sacompay.chat.api.dto.*;
import vn.sacompay.chat.model.TaskDraft;
import vn.sacompay.chat.support.*;
import vn.sacompay.chat.support.ChatProtocol;
import vn.sacompay.chat.topup.PhoneNumbers;

import java.util.Objects;

/** Draft action validation shared by turn persistence and task processing. */
public final class DraftActions {
    private DraftActions() {}

    public static void validateAction(TaskDraft draft, ActionInput action) {
        if (draft == null
                || action == null
                || !Objects.equals(draft.draftId(), action.draftId())
                || action.version() == null
                || action.version() != draft.version()) throw ApiException.stale();
        if (action.effectiveType() == ActionType.EDIT_DRAFT) {
            validateChanges(action.changes(), draft.taskType());
            return;
        }
        if (!(draft instanceof TransferDraft transfer)
                || transfer.options().stream()
                        .noneMatch(o -> Objects.equals(o.ref(), action.optionRef())))
            throw ApiException.stale();
    }

    public static void validateChanges(DraftChanges changes) {
        if (changes == null || changes.isEmpty())
            throw ApiException.bad("Thay đổi phiếu không hợp lệ.");
        if (changes.amount() != null && (changes.amount() <= 0 || changes.amount() > 999999999999L))
            throw ApiException.bad("Số tiền không hợp lệ.");
        validateText(changes.bankCode(), 128, false);
        validateText(changes.accountNo(), 128, false);
        validateText(changes.reference(), ChatProtocol.REFERENCE_LIMIT, true);
        validateText(changes.sourceAccountRef(), 128, false);
        validateText(changes.phoneNumber(), 128, false);
        if (changes.accountNo() != null && !AccountIdentifier.valid(changes.accountNo()))
            throw ApiException.bad("Thông tin sửa phiếu không hợp lệ.");
        if (changes.phoneNumber() != null && PhoneNumbers.normalize(changes.phoneNumber()) == null)
            throw ApiException.bad("Số điện thoại không hợp lệ.");
    }

    private static void validateChanges(DraftChanges changes, TaskType task) {
        validateChanges(changes);
        if (task == TaskType.TOPUP
                ? changes.bankCode() != null
                        || changes.accountNo() != null
                        || changes.reference() != null
                : changes.phoneNumber() != null)
            throw ApiException.bad("Trường sửa không thuộc loại phiếu hiện tại.");
    }

    private static void validateText(String value, int max, boolean blankAllowed) {
        if (value != null && (value.length() > max || !blankAllowed && value.isBlank()))
            throw ApiException.bad("Thông tin sửa phiếu không hợp lệ.");
    }
}
