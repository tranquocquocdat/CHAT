package io.marketplace.services.chat.common.exception;

import io.marketplace.services.chat.model.api.ApiErrorItem;
import io.marketplace.services.chat.model.api.ErrorResponse;

import java.util.List;

public final class ErrorResponses {
    private ErrorResponses() {}

    public static ErrorResponse internal() {
        return of(ErrorCode.INTERNAL_SERVER_STATUS, ErrorCode.INTERNAL_SERVER_ERROR, null);
    }

    public static ErrorResponse of(BusinessException error) {
        if (error instanceof ApiException && error.status == ErrorCode.INTERNAL_SERVER_STATUS) {
            return of(ErrorCode.INTERNAL_SERVER_STATUS, error.code, error.getMessage());
        }
        return new ErrorResponse(
                List.of(new ApiErrorItem(error.code, error.getMessage(), error.isShowMessage())));
    }

    public static ErrorResponse of(int status, String code, String message) {
        if (status == ErrorCode.INTERNAL_SERVER_STATUS) {
            code = ErrorCode.INTERNAL_SERVER_ERROR;
            message = ErrorCode.INTERNAL_ERROR_MESSAGE;
        }
        boolean showMessage =
                status >= ErrorCode.BAD_REQUEST
                        && status < ErrorCode.INTERNAL_SERVER_STATUS
                        && status != ErrorCode.UNAUTHORIZED
                        && status != ErrorCode.FORBIDDEN;
        return new ErrorResponse(List.of(new ApiErrorItem(code, message, showMessage)));
    }
}
