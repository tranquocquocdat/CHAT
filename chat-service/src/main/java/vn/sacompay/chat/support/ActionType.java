package vn.sacompay.chat.support;

/**
 * Enum for action types that users can perform on drafts.
 */
public enum ActionType {
    SELECT_OPTION,
    EDIT_DRAFT;

    public static boolean isValid(String type) {
        try {
            valueOf(type);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
