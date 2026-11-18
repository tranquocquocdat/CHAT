package vn.sacompay.chat.api;

import vn.sacompay.chat.support.ApiException;

import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import java.util.*;

@RestControllerAdvice
public class ApiErrors {
    @ExceptionHandler(ApiException.class)
    ResponseEntity<Map<String, Object>> error(ApiException e) {
        return ResponseEntity.status(e.status)
                .body(Map.of("code", e.code, "message", e.getMessage(), "retryable", e.retryable));
    }

    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class
    })
    ResponseEntity<Map<String, Object>> invalid(Exception e) {
        return error(ApiException.bad("JSON hoặc tham số không hợp lệ."));
    }

    @ExceptionHandler(org.springframework.dao.DataAccessException.class)
    ResponseEntity<Map<String, Object>> persistence(Exception e) {
        return error(
                new ApiException(
                        503,
                        "PERSISTENCE_UNAVAILABLE",
                        "Dữ liệu tạm thời không khả dụng. Hãy thử lại cùng mã tin nhắn.",
                        true));
    }
}
