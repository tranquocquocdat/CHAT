package vn.sacompay.chat.transfer;

import vn.sacompay.chat.support.AccountIdentifier;
import vn.sacompay.chat.support.ApiException;
import vn.sacompay.chat.support.Json;
import vn.sacompay.chat.support.TaskType;
import vn.sacompay.chat.topup.PhoneNumbers;

import java.util.*;

/** Draft action validation shared by turn persistence and transfer processing. */
public final class DraftActions {
    public static void validateAction(Map<String, Object> draft, Map<String, Object> action) {
        if (draft == null
                || !Objects.equals(draft.get("draft_id"), action.get("draft_id"))
                || !(action.get("version") instanceof Number n)
                || n.intValue() != ((Number) draft.get("version")).intValue())
            throw ApiException.stale();
        if ("EDIT_DRAFT".equals(action.get("type"))) {
            validateChanges(Json.map(action.get("changes")), TaskType.fromDraft(draft));
            return;
        }
        Object options = draft.get("_options");
        if (!(options instanceof List<?> list)
                || list.stream()
                        .noneMatch(
                                o ->
                                        Objects.equals(
                                                Json.map(o).get("ref"), action.get("option_ref"))))
            throw ApiException.stale();
    }

    public static void validateChanges(Map<String, Object> changes) {
        if (changes.isEmpty()
                || !Set.of(
                                "bank_code",
                                "account_no",
                                "amount",
                                "reference",
                                "source_account_ref",
                                "phone_number")
                        .containsAll(changes.keySet()))
            throw ApiException.bad("Thay đổi phiếu không hợp lệ.");
        for (var entry : changes.entrySet()) {
            Object value = entry.getValue();
            String field = entry.getKey();
            if (field.equals("amount")) {
                if (!(value instanceof Integer || value instanceof Long)
                        || ((Number) value).longValue() <= 0
                        || ((Number) value).longValue() > 999999999999L)
                    throw ApiException.bad("Số tiền không hợp lệ.");
            } else if (!(value instanceof String s)
                    || s.length() > (field.equals("reference") ? 190 : 128)
                    || (!field.equals("reference") && s.isBlank())
                    || (field.equals("account_no") && !AccountIdentifier.valid(s)))
                throw ApiException.bad("Thông tin sửa phiếu không hợp lệ.");
            else if (field.equals("phone_number") && PhoneNumbers.normalize((String) value) == null)
                throw ApiException.bad("Số điện thoại không hợp lệ.");
        }
    }

    private static void validateChanges(Map<String, Object> changes, TaskType task) {
        validateChanges(changes);
        Set<String> allowed =
                task == TaskType.TOPUP
                        ? Set.of("phone_number", "amount", "source_account_ref")
                        : Set.of(
                                "bank_code",
                                "account_no",
                                "amount",
                                "reference",
                                "source_account_ref");
        if (!allowed.containsAll(changes.keySet()))
            throw ApiException.bad("Trường sửa không thuộc loại phiếu hiện tại.");
    }
}
