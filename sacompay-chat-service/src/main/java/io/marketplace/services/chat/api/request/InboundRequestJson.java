package io.marketplace.services.chat.api.request;

import com.fasterxml.jackson.annotation.Nulls;

import io.marketplace.services.chat.model.api.EditDraftRequest;
import io.marketplace.services.chat.utils.Json;

import org.springframework.stereotype.Component;

import tools.jackson.databind.*;
import tools.jackson.databind.cfg.*;
import tools.jackson.databind.type.LogicalType;

@Component
public final class InboundRequestJson {
    private final ObjectMapper mapper;
    private final ObjectMapper editMapper;

    public InboundRequestJson(Json json) {
        mapper =
                json.mapper
                        .rebuild()
                        .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                        .enable(EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
                        .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                        .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
                        .withCoercionConfig(
                                LogicalType.Textual,
                                config ->
                                        config.setCoercion(
                                                        CoercionInputShape.Integer,
                                                        CoercionAction.Fail)
                                                .setCoercion(
                                                        CoercionInputShape.Float,
                                                        CoercionAction.Fail)
                                                .setCoercion(
                                                        CoercionInputShape.Boolean,
                                                        CoercionAction.Fail))
                        .build();
        editMapper =
                mapper.rebuild()
                        .changeDefaultNullHandling(value -> value.withValueNulls(Nulls.FAIL))
                        .build();
    }

    public <T> T read(JsonNode body, Class<T> requestType) {
        return (requestType == EditDraftRequest.class ? editMapper : mapper)
                .treeToValue(body, requestType);
    }
}
