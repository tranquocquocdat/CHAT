package io.marketplace.services.chat.common.exception;

import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.i18n.MessageService;
import io.marketplace.services.chat.model.api.ErrorResponse;
import io.marketplace.services.chat.model.api.ImageInput;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.dao.DataAccessException;
import org.springframework.http.*;
import org.springframework.http.ResponseEntity.BodyBuilder;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import tools.jackson.databind.DatabindException;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;

@RestControllerAdvice
@RequiredArgsConstructor
@Slf4j
public class ApiExceptionHandler {
    private final MessageService messageService;

    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ErrorResponse> error(BusinessException e) {
        BodyBuilder response = ResponseEntity.status(e.status);
        if (e.status == ErrorCode.UNAUTHORIZED) {
            response.header(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        }
        ErrorResponse body = ErrorResponses.of(e);
        if (e instanceof LocalizedApiException localized) {
            body.getErrors()
                    .getFirst()
                    .setMessage(messageService.getMessage(localized.messageKey()));
        }
        return response.body(body);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorResponse> validation(MethodArgumentNotValidException exception) {
        boolean imageTooLarge = false;
        boolean invalidImage = false;
        boolean missingRequiredField = false;
        for (FieldError field : exception.getBindingResult().getFieldErrors()) {
            if ("Size".equals(field.getCode()) && "image.dataBase64".equals(field.getField())) {
                imageTooLarge = true;
            }
            if ("NotNull".equals(field.getCode())) {
                missingRequiredField = true;
                if (field.getField().startsWith(ChatProtocol.IMAGE_PROPERTY + ".")) {
                    invalidImage = true;
                }
            }
        }
        if (imageTooLarge) {
            return error(
                    new ApiException(
                            ErrorCode.PAYLOAD_TOO_LARGE,
                            ErrorCode.IMAGE_TOO_LARGE,
                            messageService.getMessage("error.image_empty_or_large"),
                            false));
        }
        if (invalidImage) {
            return error(
                    new LocalizedApiException(
                            ErrorCode.UNSUPPORTED_MEDIA_TYPE,
                            ErrorCode.UNSUPPORTED_IMAGE,
                            "error.unsupported_image"));
        }
        if (missingRequiredField) {
            return error(ApiException.bad(messageService.getMessage("wire.required_field")));
        }
        return error(ApiException.bad(messageService.getMessage("api.invalid_json_or_params")));
    }

    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        HandlerMethodValidationException.class,
        MethodArgumentTypeMismatchException.class
    })
    ResponseEntity<ErrorResponse> invalid(Exception e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof BusinessException business) {
                return error(business);
            }
            if (cause instanceof DatabindException binding) {
                if (binding instanceof MismatchedInputException mismatch
                        && mismatch.getTargetType() == ImageInput.class) {
                    return error(LocalizedApiException.badRequest("wire.invalid_image"));
                }
                if (binding.getPath().stream()
                        .anyMatch(
                                reference ->
                                        ChatProtocol.IMAGE_PROPERTY.equals(
                                                reference.getPropertyName()))) {
                    return error(
                            new LocalizedApiException(
                                    ErrorCode.UNSUPPORTED_MEDIA_TYPE,
                                    ErrorCode.UNSUPPORTED_IMAGE,
                                    "error.unsupported_image"));
                }
                return error(
                        LocalizedApiException.badRequest(
                                binding instanceof UnrecognizedPropertyException
                                        ? "error.unsupported_field"
                                        : "wire.invalid_field_type"));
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
