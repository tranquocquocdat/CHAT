package io.marketplace.services.chat.common.constant;

/** Outcome of image analysis; missing or unrecognized results are never treated as OK. */
public enum AiImageStatus {
    OK,
    TIMEOUT,
    ERROR,
    NOT_A_DOCUMENT;

    public static AiImageStatus fromValue(String value) {
        if (value == null || value.isEmpty()) return null;
        return switch (value) {
            case "OK" -> OK;
            case "TIMEOUT" -> TIMEOUT;
            case "ERROR" -> ERROR;
            case "NOT_A_DOCUMENT" -> NOT_A_DOCUMENT;
            default -> null;
        };
    }
}
