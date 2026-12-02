package io.marketplace.services.chat.common.exception;

import org.springframework.http.HttpStatus;

public final class ServiceUnavailableException extends BusinessException {
    public ServiceUnavailableException(String code, String message, boolean showMessage) {
        super(HttpStatus.SERVICE_UNAVAILABLE.value(), code, message, showMessage);
    }
}
