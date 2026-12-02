package io.marketplace.services.chat.common.exception;

import lombok.Getter;

/** Explicit HTTP status and customer-facing error contract, independent of persistence/AI. */
@Getter
public class BusinessException extends RuntimeException {
    public final int status;
    public final String code;
    private final boolean showMessage;

    public BusinessException(int status, String code, String message, boolean showMessage) {
        super(message);
        this.status = status;
        this.code = code;
        this.showMessage = showMessage;
    }
}
