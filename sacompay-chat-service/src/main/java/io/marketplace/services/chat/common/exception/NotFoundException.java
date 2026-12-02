package io.marketplace.services.chat.common.exception;

import org.springframework.http.HttpStatus;

public final class NotFoundException extends BusinessException {
    public NotFoundException(String code, String message, boolean showMessage) {
        super(HttpStatus.NOT_FOUND.value(), code, message, showMessage);
    }
}
