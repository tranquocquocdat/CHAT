package io.marketplace.services.chat.common.exception;

import io.marketplace.services.chat.common.constant.ErrorCode;
import io.marketplace.services.chat.common.i18n.MessageService;

/**
 * Existing call sites retain the fourth argument's retryable meaning. New code uses typed
 * exceptions.
 */
public class ApiException extends BusinessException {
    public final boolean retryable;

    public ApiException(int status, String code, String message, boolean retryable) {
        super(
                status,
                code,
                message,
                status >= 400 && status < 500 && status != 401 && status != 403);
        this.retryable = retryable;
    }

    public static ApiException bad(String message) {
        return new ApiException(ErrorCode.BAD_REQUEST, ErrorCode.INVALID_REQUEST, message, false);
    }

    public static ApiException missing(MessageService messages) {
        return new ApiException(
                ErrorCode.NOT_FOUND,
                ErrorCode.CHAT_NOT_FOUND,
                messages.getMessage("exception.chat_not_found"),
                false);
    }

    public static ApiException pending(MessageService messages) {
        return new ApiException(
                ErrorCode.CONFLICT,
                ErrorCode.TURN_IN_PROGRESS,
                messages.getMessage("exception.turn_in_progress"),
                true);
    }

    public static ApiException stale(MessageService messages) {
        return new ApiException(
                ErrorCode.CONFLICT,
                ErrorCode.STALE_DRAFT,
                messages.getMessage("exception.stale_draft"),
                false);
    }
}
