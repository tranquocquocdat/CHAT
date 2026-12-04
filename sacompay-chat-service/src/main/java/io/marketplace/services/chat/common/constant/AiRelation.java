package io.marketplace.services.chat.common.constant;

/** How the message relates to the current business task. */
public enum AiRelation {
    NEW,
    CONTINUE,
    OTHER;

    public static AiRelation fromValue(String value) {
        if (value == null) return null;
        return switch (value) {
            case "new" -> NEW;
            case "continue" -> CONTINUE;
            case "other" -> OTHER;
            default -> throw new IllegalArgumentException("Unknown AI relation: " + value);
        };
    }
}
