package vn.sacompay.chat.transfer;

import vn.sacompay.chat.demo.Fixtures;

/**
 * A whole affirmative command is required; a name or negated occurrence is not cancellation
 * evidence.
 */
final class CancellationIntent {
    static boolean matches(String text) {
        if (text == null) return false;
        if (text.strip().matches("(?iu)hủy[.!?\\s]*")) return true;
        return Fixtures.normalize(text)
                .matches(
                        "^(?:sami[, ]+)?(?:vui long )?(?:huy (?:phieu|giao dich|chuyen tien)(?: nay)?|thoi khong chuyen nua|khong chuyen nua|cancel)(?: giup (?:toi|minh))?[.!?\\s]*$");
    }
}
