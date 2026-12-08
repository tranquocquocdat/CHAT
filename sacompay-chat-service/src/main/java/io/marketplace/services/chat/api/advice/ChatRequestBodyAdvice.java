package io.marketplace.services.chat.api.advice;

import com.fasterxml.jackson.annotation.JsonProperty;

import io.marketplace.services.chat.api.request.InboundMessage;
import io.marketplace.services.chat.api.request.InboundMessageContext;
import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.exception.ErrorCode;
import io.marketplace.services.chat.common.exception.LocalizedApiException;
import io.marketplace.services.chat.model.api.*;
import io.marketplace.services.chat.service.validation.MessageValidator;
import io.marketplace.services.chat.utils.CanonicalPayload;
import io.marketplace.services.chat.utils.ContextUtils;
import io.marketplace.services.chat.utils.Json;

import lombok.RequiredArgsConstructor;

import org.springframework.core.MethodParameter;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;

import tools.jackson.databind.JsonNode;

import java.io.*;
import java.lang.reflect.Type;
import java.util.*;
import java.util.stream.Collectors;

@ControllerAdvice
@RequiredArgsConstructor
public class ChatRequestBodyAdvice extends RequestBodyAdviceAdapter {
    private final Json json;
    private final InboundMessageContext inboundContext;
    private final MessageValidator messageValidator;
    private static final Set<Class<?>> REQUEST_TYPES =
            Set.of(MessageRequest.class, EditDraftRequest.class, UpdateDraftResultRequest.class);

    @Override
    public boolean supports(
            MethodParameter parameter,
            Type targetType,
            Class<? extends HttpMessageConverter<?>> converterType) {
        return REQUEST_TYPES.contains(parameter.getParameterType());
    }

    @Override
    public HttpInputMessage beforeBodyRead(
            HttpInputMessage input,
            MethodParameter parameter,
            Type targetType,
            Class<? extends HttpMessageConverter<?>> converterType)
            throws IOException {
        byte[] bytes = input.getBody().readAllBytes();
        JsonNode body;
        try {
            body = json.mapper.readTree(bytes);
        } catch (RuntimeException error) {
            throw LocalizedApiException.badRequest("wire.invalid_json");
        }
        if (parameter.getParameterType() == MessageRequest.class) {
            var inbound = message(body);
            inbound.message().setLanguage(ContextUtils.language());
            messageValidator.validateFields(inbound.message());
            inboundContext.set(inbound);
        } else {
            lifecycle(body, parameter.getParameterType());
        }
        return new HttpInputMessage() {
            @Override
            public InputStream getBody() {
                return new ByteArrayInputStream(bytes);
            }

            @Override
            public HttpHeaders getHeaders() {
                return input.getHeaders();
            }
        };
    }

    private InboundMessage message(JsonNode root) {
        fields(root, supportedFields(MessageRequest.class));
        String type = string(root, "type", true);
        MessageRequest.TypeEnum messageType;
        try {
            messageType = MessageRequest.TypeEnum.fromValue(type);
        } catch (RuntimeException e) {
            throw LocalizedApiException.badRequest("error.invalid_message_type");
        }
        MessageRequest request =
                new MessageRequest(string(root, "clientMessageId", true), messageType)
                        .text(string(root, ChatProtocol.TEXT_PROPERTY, false))
                        .language(string(root, "language", false))
                        .image(image(root.get(ChatProtocol.IMAGE_PROPERTY)));
        return new InboundMessage(request, CanonicalPayload.hash(root, json.mapper));
    }

    private static void lifecycle(JsonNode body, Class<?> requestType) {
        boolean edit = requestType == EditDraftRequest.class;
        fields(body, supportedFields(requestType));
        String version = edit ? "version" : "executedVersion";
        if (!body.path("requestId").isString()
                || !body.path(version).isIntegralNumber()
                || !body.path(version).canConvertToInt()) {
            throw LocalizedApiException.badRequest("wire.invalid_request_version");
        }
        if (edit) {
            var changes = body.path("changes");
            fields(changes, supportedFields(DraftChanges.class));
            for (var property : changes.properties()) {
                if (property.getKey().equals("amount")
                        ? (!property.getValue().isIntegralNumber()
                                || !property.getValue().canConvertToLong())
                        : !property.getValue().isString()) {
                    throw LocalizedApiException.badRequest("wire.invalid_change");
                }
            }
        } else if (!body.path("transactionId").isString()) {
            throw LocalizedApiException.badRequest("wire.transaction_id_missing");
        }
    }

    private static ImageInput image(JsonNode value) {
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isObject()) {
            throw LocalizedApiException.badRequest("wire.invalid_image");
        }
        if (!exactFields(value, supportedFields(ImageInput.class))
                || !value.path("mediaType").isString()
                || !value.path("dataBase64").isString()
                || !Set.of("image/png", "image/jpeg")
                        .contains(value.path("mediaType").asString())) {
            throw new LocalizedApiException(
                    ErrorCode.UNSUPPORTED_MEDIA_TYPE,
                    ErrorCode.UNSUPPORTED_IMAGE,
                    "error.unsupported_image");
        }
        return new ImageInput(
                ImageInput.MediaTypeEnum.fromValue(value.get("mediaType").stringValue()),
                value.get("dataBase64").stringValue());
    }

    private static String string(JsonNode value, String field, boolean required) {
        JsonNode item = value.get(field);
        if (item == null || item.isNull()) {
            if (required) {
                throw LocalizedApiException.badRequest("wire.required_field");
            }
            return null;
        }
        if (!item.isString()) {
            throw LocalizedApiException.badRequest("wire.invalid_field_type");
        }
        return item.stringValue();
    }

    private static void fields(JsonNode value, Set<String> allowed) {
        if (value == null || !value.isObject()) {
            throw LocalizedApiException.badRequest("wire.invalid_object");
        }
        value.propertyNames()
                .iterator()
                .forEachRemaining(
                        field -> {
                            if (!allowed.contains(field)) {
                                throw LocalizedApiException.badRequest("error.unsupported_field");
                            }
                        });
    }

    private static boolean exactFields(JsonNode value, Set<String> expected) {
        if (!value.isObject() || value.size() != expected.size()) {
            return false;
        }
        return expected.stream().allMatch(value::has);
    }

    private static Set<String> supportedFields(Class<?> modelType) {
        return Arrays.stream(modelType.getMethods())
                .map(method -> method.getAnnotation(JsonProperty.class))
                .filter(Objects::nonNull)
                .map(JsonProperty::value)
                .collect(Collectors.toUnmodifiableSet());
    }
}
