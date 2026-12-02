package io.marketplace.services.chat.controller.advice;

import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.model.api.EditDraftRequest;
import io.marketplace.services.chat.model.api.UpdateDraftResultRequest;
import io.marketplace.services.chat.utils.Json;
import java.io.*;
import java.lang.reflect.Type;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.core.MethodParameter;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;
import tools.jackson.databind.JsonNode;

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
            throw ApiException.bad("Invalid JSON.");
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
            throw ApiException.bad("Invalid requestId or version.");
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
                    throw ApiException.bad("Invalid change value.");
            }
        } else if (!body.path("transactionId").isString())
            throw ApiException.bad("transactionId is required.");
        return new HttpInputMessage() {
            public InputStream getBody() {
                return new ByteArrayInputStream(bytes);
            }

            public HttpHeaders getHeaders() {
                return input.getHeaders();
            }
        };
    }

    private static void fields(JsonNode node, Set<String> allowed) {
        if (!node.isObject()) throw ApiException.bad("Expected an object.");
        for (String name : node.propertyNames())
            if (!allowed.contains(name)) throw ApiException.bad("Unknown field: " + name);
    }
}
