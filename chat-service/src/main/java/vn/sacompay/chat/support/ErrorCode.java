package vn.sacompay.chat.support;

/**
 * Constants for error codes and HTTP status codes.
 */
public final class ErrorCode {
    private ErrorCode() {}

    // HTTP Status Codes
    public static final int BAD_REQUEST = 400;
    public static final int CONFLICT = 409;
    public static final int PAYLOAD_TOO_LARGE = 413;
    public static final int UNSUPPORTED_MEDIA_TYPE = 415;
    public static final int SERVICE_UNAVAILABLE = 503;

    // Service Error Codes
    public static final String SAMI_UNAVAILABLE = "SAMI_UNAVAILABLE";
    public static final String IMAGE_DISABLED = "IMAGE_DISABLED";
    public static final String UNSUPPORTED_IMAGE = "UNSUPPORTED_IMAGE";
    public static final String IMAGE_TOO_LARGE = "IMAGE_TOO_LARGE";
    public static final String IDEMPOTENCY_CONFLICT = "IDEMPOTENCY_CONFLICT";
    public static final String TURN_OBSOLETE = "TURN_OBSOLETE";
    public static final String COORDINATION_UNAVAILABLE = "COORDINATION_UNAVAILABLE";
    public static final String INVALID_CURSOR = "INVALID_CURSOR";
}
