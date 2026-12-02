package io.marketplace.services.chat.common.exception;

import org.springframework.http.HttpStatus;

public final class InternalServerErrorException extends BusinessException {
    public InternalServerErrorException(String code, String message, boolean showMessage) {
        super(HttpStatus.INTERNAL_SERVER_ERROR.value(), code, message, showMessage);
    }
}
