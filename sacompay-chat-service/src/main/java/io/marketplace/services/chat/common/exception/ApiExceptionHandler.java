package io.marketplace.services.chat.common.exception;

import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.model.api.ErrorResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.dao.DataAccessException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
@RequiredArgsConstructor
@Slf4j
public class ApiExceptionHandler {
    private final MessageService messageService;

    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ErrorResponse> error(BusinessException e) {
        var response = ResponseEntity.status(e.status);
        if (e.status == ErrorCode.UNAUTHORIZED) {
            response.header(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        }
        var body = ErrorResponses.of(e);
        if (e instanceof LocalizedApiException localized) {
            body.getErrors()
                    .getFirst()
                    .setMessage(messageService.getMessage(localized.messageKey()));
        }
        return response.body(body);
    }

    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        MethodArgumentNotValidException.class,
        HandlerMethodValidationException.class,
        MethodArgumentTypeMismatchException.class
    })
    ResponseEntity<ErrorResponse> invalid(Exception e) {

        if (e instanceof MethodArgumentNotValidException validation
                && validation.getBindingResult().hasFieldErrors("image.dataBase64")) {
            return error(
                    new ApiException(
                            ErrorCode.PAYLOAD_TOO_LARGE,
                            ErrorCode.IMAGE_TOO_LARGE,
                            messageService.getMessage("error.image_empty_or_large"),
                            false));
        }
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof BusinessException business) {
                return error(business);
            }
        }
        return error(ApiException.bad(messageService.getMessage("api.invalid_json_or_params")));
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ErrorResponse> persistence(Exception e) {
        return error(
                new ApiException(
                        ErrorCode.SERVICE_UNAVAILABLE,
                        ErrorCode.PERSISTENCE_UNAVAILABLE,
                        messageService.getMessage("api.persistence_unavailable"),
                        true));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorResponse> unexpected(Exception e) {
        if (e instanceof org.springframework.web.ErrorResponse framework) {
            int status = framework.getStatusCode().value();
            return ResponseEntity.status(status)
                    .headers(framework.getHeaders())
                    .body(
                            ErrorResponses.of(
                                    status,
                                    ErrorCode.httpError(status),
                                    framework.getBody().getDetail()));
        }
        log.error("Unhandled API failure", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorResponses.internal());
    }
}
