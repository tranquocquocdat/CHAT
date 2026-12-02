package io.marketplace.services.chat.common.exception;

import org.springframework.http.HttpStatus;

public final class UnprocessableEntityException extends BusinessException {
    public UnprocessableEntityException(String code, String message, boolean showMessage) {
        super(HttpStatus.UNPROCESSABLE_ENTITY.value(), code, message, showMessage);
    }
}
