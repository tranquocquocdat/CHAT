package io.marketplace.services.chat.common.constant;

/** Constants for error codes and HTTP status codes. */
public final class ErrorCode {
    private ErrorCode() {}

    // HTTP Status Codes
    public static final int BAD_REQUEST = 400;
    public static final int CONFLICT = 409;
    public static final int PAYLOAD_TOO_LARGE = 413;
    public static final int UNSUPPORTED_MEDIA_TYPE = 415;
    public static final int SERVICE_UNAVAILABLE = 503;

    // Service Error Codes
    public static final String INTERNAL_SERVER_ERROR = "002.S00.500.00";
    public static final String SAMI_UNAVAILABLE = "SAMI_UNAVAILABLE";
    public static final String IMAGE_DISABLED = "IMAGE_DISABLED";
    public static final String UNSUPPORTED_IMAGE = "UNSUPPORTED_IMAGE";
    public static final String IMAGE_TOO_LARGE = "IMAGE_TOO_LARGE";
    public static final String IDEMPOTENCY_CONFLICT = "IDEMPOTENCY_CONFLICT";
    public static final String TURN_OBSOLETE = "TURN_OBSOLETE";
    public static final String INVALID_CURSOR = "INVALID_CURSOR";
    public static final String AI_BAD_REQUEST = "AI_BAD_REQUEST";
    public static final String AI_UNAUTHORIZED = "AI_UNAUTHORIZED";
    public static final String AI_IMAGE_TOO_LARGE = "AI_IMAGE_TOO_LARGE";
    public static final String AI_OUTPUT_INVALID = "AI_OUTPUT_INVALID";
    public static final String AI_RATE_LIMITED = "AI_RATE_LIMITED";
    public static final String AI_TIMEOUT = "AI_TIMEOUT";
    public static final String AI_UNAVAILABLE = "AI_UNAVAILABLE";
    public static final String INVALID_REQUEST = "INVALID_REQUEST";
    public static final String CHAT_NOT_FOUND = "CHAT_NOT_FOUND";
    public static final String TURN_IN_PROGRESS = "TURN_IN_PROGRESS";
    public static final String STALE_DRAFT = "STALE_DRAFT";
    public static final String TURN_FAILED = "TURN_FAILED";
    public static final String PERSISTENCE_UNAVAILABLE = "PERSISTENCE_UNAVAILABLE";
    public static final String IMAGE_UNREADABLE = "IMAGE_UNREADABLE";
    public static final int OK = 200;
    public static final int CREATED = 201;
    public static final int UNAUTHORIZED = 401;
    public static final int NOT_FOUND = 404;
    public static final int UNPROCESSABLE_ENTITY = 422;
    public static final int TOO_MANY_REQUESTS = 429;
    public static final int GATEWAY_TIMEOUT = 504;
}
