package io.marketplace.services.chat.common.constant;

/** Requested change to a business draft. */
public enum AiChangeType {
    FILL,
    CORRECTION,
    NEW_RECIPIENT,
    CANCEL,
    NONE;

    public static AiChangeType fromValue(String value) {
        if (value == null) return null;
        return switch (value) {
            case "fill" -> FILL;
            case "correction" -> CORRECTION;
            case "new_recipient" -> NEW_RECIPIENT;
            case "cancel" -> CANCEL;
            case "none" -> NONE;
            default -> throw new IllegalArgumentException("Unknown AI change type: " + value);
        };
    }
}
