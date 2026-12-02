package io.marketplace.services.chat.common.exception;

import org.springframework.http.HttpStatus;

public final class UnauthorizedException extends BusinessException {
    public UnauthorizedException(String code, String message, boolean showMessage) {
        super(HttpStatus.UNAUTHORIZED.value(), code, message, showMessage);
    }
}
