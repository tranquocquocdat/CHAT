package io.marketplace.services.chat.common.request;

import io.marketplace.services.chat.common.exception.LocalizedApiException;
import io.marketplace.services.chat.model.api.EditDraftRequest;
import io.marketplace.services.chat.model.api.UpdateDraftResultRequest;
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
import java.util.Set;

/** Enforce wire types and unknown-field rejection before generated binding can coerce values. */
@ControllerAdvice
@RequiredArgsConstructor
public class StrictLifecycleBodyAdvice extends RequestBodyAdviceAdapter {
    private final Json json;

    @Override
    public boolean supports(
            MethodParameter p, Type type, Class<? extends HttpMessageConverter<?>> converter) {
        return p.getParameterType() == EditDraftRequest.class
                || p.getParameterType() == UpdateDraftResultRequest.class;
    }

    @Override
    public HttpInputMessage beforeBodyRead(
            HttpInputMessage input,
            MethodParameter p,
            Type type,
            Class<? extends HttpMessageConverter<?>> converter)
            throws IOException {
        byte[] bytes = input.getBody().readAllBytes();
        JsonNode body;
        try {
            body = json.mapper.readTree(bytes);
        } catch (RuntimeException e) {
            throw LocalizedApiException.badRequest("wire.invalid_json");
        }
        boolean edit = p.getParameterType() == EditDraftRequest.class;
        fields(
                body,
                edit
                        ? Set.of("requestId", "version", "changes")
                        : Set.of("requestId", "executedVersion", "transactionId"));
        String version = edit ? "version" : "executedVersion";
        if (!body.path("requestId").isString()
                || !body.path(version).isIntegralNumber()
                || !body.path(version).canConvertToInt())
            throw LocalizedApiException.badRequest("wire.invalid_request_version");
        if (edit) {
            var changes = body.path("changes");
            fields(
                    changes,
                    Set.of(
                            "bankCode",
                            "accountNo",
                            "amount",
                            "reference",
                            "sourceAccountRef",
                            "phoneNumber"));
            for (var property : changes.properties()) {
                if (property.getKey().equals("amount")
                        ? (!property.getValue().isIntegralNumber()
                                || !property.getValue().canConvertToLong())
                        : !property.getValue().isString())
                    throw LocalizedApiException.badRequest("wire.invalid_change");
            }
        } else if (!body.path("transactionId").isString())
            throw LocalizedApiException.badRequest("wire.transaction_id_missing");
        return new BufferedRequestBody(bytes, input.getHeaders());
    }

    private static void fields(JsonNode node, Set<String> allowed) {
        if (node == null || !node.isObject())
            throw LocalizedApiException.badRequest("wire.expected_object");
        for (String name : node.propertyNames())
            if (!allowed.contains(name))
                throw LocalizedApiException.badRequest("error.unsupported_field");
    }
}
