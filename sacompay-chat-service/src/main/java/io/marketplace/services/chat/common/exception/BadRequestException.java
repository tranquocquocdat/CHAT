package io.marketplace.services.chat.common.exception;

import org.springframework.http.HttpStatus;

public final class BadRequestException extends BusinessException {
    public BadRequestException(String code, String message, boolean showMessage) {
        super(HttpStatus.BAD_REQUEST.value(), code, message, showMessage);
    }
}
