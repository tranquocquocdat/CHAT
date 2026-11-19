package vn.sacompay.chat.support;

/**
 * Enum for message types supported by the chat service.
 */
public enum MessageType {
    TEXT,
    IMAGE,
    ACTION;

    public static boolean isValid(String type) {
        try {
            valueOf(type);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
