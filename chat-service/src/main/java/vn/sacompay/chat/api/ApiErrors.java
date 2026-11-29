package vn.sacompay.chat.api;

import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;

import vn.sacompay.chat.support.ApiException;
import vn.sacompay.chat.support.ErrorCode;
import vn.sacompay.chat.generated.model.ErrorResponse;

@RestControllerAdvice
public class ApiErrors {
    @ExceptionHandler(ApiException.class)
    ResponseEntity<ErrorResponse> error(ApiException e) {
        return ResponseEntity.status(e.status)
                .body(new ErrorResponse(e.code, e.getMessage(), e.retryable));
    }

    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        org.springframework.web.bind.MethodArgumentNotValidException.class,
        org.springframework.web.method.annotation.HandlerMethodValidationException.class,
        org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class
    })
    ResponseEntity<ErrorResponse> invalid(Exception e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause())
            if (cause instanceof ApiException api) return error(api);
        return error(ApiException.bad("JSON hoặc tham số không hợp lệ."));
    }

    @ExceptionHandler(org.springframework.dao.DataAccessException.class)
    ResponseEntity<ErrorResponse> persistence(Exception e) {
        return error(
                new ApiException(
                        ErrorCode.SERVICE_UNAVAILABLE,
                        ErrorCode.PERSISTENCE_UNAVAILABLE,
                        "Dữ liệu tạm thời không khả dụng. Hãy thử lại cùng mã tin nhắn.",
                        true));
    }
}
