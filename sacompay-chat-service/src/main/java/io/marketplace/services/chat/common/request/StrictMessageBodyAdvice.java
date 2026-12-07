package io.marketplace.services.chat.common.request;

import io.marketplace.services.chat.common.exception.LocalizedApiException;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.service.validation.MessageValidator;
import io.marketplace.services.chat.utils.ContextUtils;
import io.marketplace.services.chat.utils.Json;

import lombok.RequiredArgsConstructor;

import org.jspecify.annotations.NonNull;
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
    private final Json json;
    private final InboundMessageContext inboundContext;
    private final MessageValidator validator;

    @Override
    public boolean supports(
            MethodParameter parameter,
            @NonNull Type targetType,
            @NonNull Class<? extends HttpMessageConverter<?>> converterType) {
        return parameter.getParameterType() == MessageRequest.class;
    }

    @Override
    public HttpInputMessage beforeBodyRead(
            HttpInputMessage input,
            @NonNull MethodParameter parameter,
            @NonNull Type targetType,
            @NonNull Class<? extends HttpMessageConverter<?>> converterType)
            throws IOException {
        byte[] body = input.getBody().readAllBytes();
        try {
            var inbound = json.mapper.readValue(body, InboundMessage.class);
            if (inbound == null) throw LocalizedApiException.badRequest("wire.invalid_object");
            var message = inbound.message();
            message.setLanguage(ContextUtils.language());
            validator.validateFields(message);
            inboundContext.set(inbound);
        } catch (JacksonException e) {
            throw new HttpMessageNotReadableException("Invalid chat request", e, input);
        }
        return new BufferedRequestBody(body, input.getHeaders());
    }
}
