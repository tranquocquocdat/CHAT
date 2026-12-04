package io.marketplace.services.chat.controller.advice;

import io.marketplace.services.chat.common.exception.LocalizedApiException;
import io.marketplace.services.chat.common.request.BufferedRequestBody;
import io.marketplace.services.chat.common.request.InboundMessage;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.service.validation.MessageValidator;
import io.marketplace.services.chat.utils.ContextUtils;
import io.marketplace.services.chat.utils.Json;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.core.MethodParameter;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;

import tools.jackson.core.JacksonException;

import java.io.IOException;
import java.lang.reflect.Type;

/** Preserve original JSON presence/types and hash before the generated model binds it. */
@ControllerAdvice
@RequiredArgsConstructor
public class StrictMessageBodyAdvice extends RequestBodyAdviceAdapter {
    private static final String INBOUND = StrictMessageBodyAdvice.class.getName() + ".inbound";
    private final Json json;
    private final HttpServletRequest request;
    private final MessageValidator validator;

    @Override
    public boolean supports(
            MethodParameter parameter,
            Type targetType,
            Class<? extends HttpMessageConverter<?>> converterType) {
        return parameter.getParameterType() == MessageRequest.class;
    }

    @Override
    public HttpInputMessage beforeBodyRead(
            HttpInputMessage input,
            MethodParameter parameter,
            Type targetType,
            Class<? extends HttpMessageConverter<?>> converterType)
            throws IOException {
        byte[] body = input.getBody().readAllBytes();
        try {
            var inbound = json.mapper.readValue(body, InboundMessage.class);
            if (inbound == null) throw LocalizedApiException.badRequest("wire.invalid_object");
            var message = inbound.message();
            message.setLanguage(ContextUtils.language());
            validator.validateFields(message);
            request.setAttribute(INBOUND, inbound);
        } catch (JacksonException e) {
            throw new HttpMessageNotReadableException("Invalid chat request", e, input);
        }
        return new BufferedRequestBody(body, input.getHeaders());
    }

    public static InboundMessage inbound(HttpServletRequest request) {
        if (request.getAttribute(INBOUND) instanceof InboundMessage inbound) return inbound;
        throw new IllegalStateException("Strict chat request was not decoded");
    }
}
