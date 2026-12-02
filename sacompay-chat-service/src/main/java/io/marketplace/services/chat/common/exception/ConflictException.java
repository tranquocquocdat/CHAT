package io.marketplace.services.chat.common.exception;

import org.springframework.http.HttpStatus;

public final class ConflictException extends BusinessException {
    public ConflictException(String code, String message, boolean showMessage) {
        super(HttpStatus.CONFLICT.value(), code, message, showMessage);
    }
}
