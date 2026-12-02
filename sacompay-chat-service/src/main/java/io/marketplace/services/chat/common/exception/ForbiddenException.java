package io.marketplace.services.chat.common.exception;

import org.springframework.http.HttpStatus;

public final class ForbiddenException extends BusinessException {
    public ForbiddenException(String code, String message, boolean showMessage) {
        super(HttpStatus.FORBIDDEN.value(), code, message, showMessage);
    }
}
