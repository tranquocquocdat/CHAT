package io.marketplace.services.chat.common.exception;

import java.util.Locale;

/** HTTP statuses and numeric Mobile error codes; constant names are never wire values. */
public final class ErrorCode {
    private ErrorCode() {}

    // HTTP statuses.
    public static final int BAD_REQUEST = 400;
    public static final int CONFLICT = 409;
    public static final int PAYLOAD_TOO_LARGE = 413;
    public static final int UNSUPPORTED_MEDIA_TYPE = 415;
    public static final int SERVICE_UNAVAILABLE = 503;
    public static final int OK = 200;
    public static final int CREATED = 201;
    public static final int UNAUTHORIZED = 401;
    public static final int NOT_FOUND = 404;
    public static final int UNPROCESSABLE_ENTITY = 422;
    public static final int TOO_MANY_REQUESTS = 429;
    public static final int GATEWAY_TIMEOUT = 504;

    // Mobile error codes. Keep aligned with contracts/chat-error-codes.json.
    public static final String INVALID_REQUEST = "013.S01.400.07";
    public static final String INVALID_CURSOR = "013.S01.400.08";
    public static final String AUTHENTICATION_REQUIRED = "013.S01.401.01";
    public static final String ADMIN_LOCK = "013.S01.403.01";
    public static final String CHAT_NOT_FOUND = "013.S01.404.01";
    public static final String IDEMPOTENCY_CONFLICT = "013.S01.409.01";
    public static final String TURN_IN_PROGRESS = "013.S01.409.02";
    public static final String STALE_DRAFT = "013.S01.409.03";
    public static final String TURN_FAILED = "013.S01.409.04";
    public static final String TURN_OBSOLETE = "013.S01.409.05";
    public static final String TRANSACTION_NOT_FINAL = "013.S01.409.06";
    public static final String TRANSACTION_MISMATCH = "013.S01.409.07";
    public static final String TRANSACTION_ALREADY_LINKED = "013.S01.409.08";
    public static final String IMAGE_TOO_LARGE = "013.S01.413.01";
    public static final String IMAGE_DISABLED = "013.S01.415.01";
    public static final String UNSUPPORTED_IMAGE = "013.S01.415.02";
    public static final String SAMI_UNAVAILABLE = "013.S01.503.01";
    public static final String PERSISTENCE_UNAVAILABLE = "013.S01.503.02";
    public static final String RESULT_LOOKUP_UNAVAILABLE = "013.S01.503.03";
    public static final String INTERNAL_SERVER_ERROR = "002.S00.500.00";

    // Internal AI protocol markers; not Mobile error codes.
    public static final String AI_BAD_REQUEST = "AI_BAD_REQUEST";
    public static final String AI_UNAUTHORIZED = "AI_UNAUTHORIZED";
    public static final String AI_IMAGE_TOO_LARGE = "AI_IMAGE_TOO_LARGE";
    public static final String AI_OUTPUT_INVALID = "AI_OUTPUT_INVALID";
    public static final String AI_RATE_LIMITED = "AI_RATE_LIMITED";
    public static final String AI_TIMEOUT = "AI_TIMEOUT";
    public static final String AI_UNAVAILABLE = "AI_UNAVAILABLE";
    public static final String IMAGE_UNREADABLE = "IMAGE_UNREADABLE";

    public static String httpError(int status) {
        return String.format(Locale.ROOT, "013.S01.%03d.00", status);
    }
}
