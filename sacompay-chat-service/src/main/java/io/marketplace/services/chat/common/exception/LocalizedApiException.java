package io.marketplace.services.chat.common.exception;

/** The HTTP error handler resolves this key using the request locale. */
public final class LocalizedApiException extends ApiException {
    private final String messageKey;

    public LocalizedApiException(int status, String code, String messageKey) {
        this(status, code, messageKey, false);
    }

    public LocalizedApiException(int status, String code, String messageKey, boolean retryable) {
        super(status, code, messageKey, retryable);
        this.messageKey = messageKey;
    }

    public String messageKey() {
        return messageKey;
    }

    public static LocalizedApiException badRequest(String key) {
        return new LocalizedApiException(ErrorCode.BAD_REQUEST, ErrorCode.INVALID_REQUEST, key);
    }
}
