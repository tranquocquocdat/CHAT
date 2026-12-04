package io.marketplace.services.chat.mapper;

import io.marketplace.services.chat.common.constant.ErrorCode;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.exception.BusinessException;
import io.marketplace.services.chat.model.api.ApiErrorItem;
import io.marketplace.services.chat.model.api.ErrorResponse;

import java.util.List;

/** One error contract for controllers and servlet filters. */
public final class ErrorResponses {
    private ErrorResponses() {}

    public static ErrorResponse of(BusinessException error) {
        if (error instanceof ApiException && error.status == 500)
            return of(500, error.code, error.getMessage());
        return new ErrorResponse(
                List.of(new ApiErrorItem(error.code, error.getMessage(), error.isShowMessage())));
    }

    public static ErrorResponse of(int status, String code, String message) {
        if (status == 500) {
            code = ErrorCode.INTERNAL_SERVER_ERROR;
            message = "Internal Server Error.";
        }
        boolean showMessage = status >= 400 && status < 500 && status != 401 && status != 403;
        return new ErrorResponse(List.of(new ApiErrorItem(code, message, showMessage)));
    }
}
