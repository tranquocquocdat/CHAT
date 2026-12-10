package io.marketplace.services.chat.api.request;

import io.marketplace.services.chat.common.exception.LocalizedApiException;
import io.marketplace.services.chat.model.api.EditDraftRequest;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.model.api.UpdateDraftResultRequest;
import io.marketplace.services.chat.utils.CanonicalPayload;
import io.marketplace.services.chat.utils.Json;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.http.*;
import org.springframework.http.converter.AbstractHttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.stereotype.Component;

import tools.jackson.databind.DatabindException;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.util.Set;

@Component
@NullMarked
public class ChatRequestConverter extends AbstractHttpMessageConverter<Object> {
    private static final Set<Class<?>> REQUEST_TYPES =
            Set.of(MessageRequest.class, EditDraftRequest.class, UpdateDraftResultRequest.class);
    private final Json json;
    private final InboundMessageContext inboundContext;
    private final InboundRequestJson inboundRequestJson;

    public ChatRequestConverter(
            Json json,
            InboundMessageContext inboundContext,
            InboundRequestJson inboundRequestJson) {
        super(MediaType.APPLICATION_JSON, new MediaType("application", "*+json"));
        this.json = json;
        this.inboundContext = inboundContext;
        this.inboundRequestJson = inboundRequestJson;
    }

    @Override
    protected boolean supports(Class<?> type) {
        return REQUEST_TYPES.contains(type);
    }

    @Override
    public boolean canWrite(Class<?> type, @Nullable MediaType mediaType) {
        return false;
    }

    @Override
    protected Object readInternal(Class<?> type, HttpInputMessage input) throws IOException {
        JsonNode body;
        try {
            body = json.mapper.readTree(input.getBody());
        } catch (RuntimeException error) {
            throw LocalizedApiException.badRequest("wire.invalid_json");
        }
        if (body == null || !body.isObject()) {
            throw LocalizedApiException.badRequest("wire.invalid_object");
        }
        Object request;
        try {
            request = inboundRequestJson.read(body, type);
        } catch (DatabindException | IllegalArgumentException error) {
            throw new HttpMessageNotReadableException(error.getMessage(), error, input);
        }
        if (request instanceof MessageRequest message) {
            inboundContext.set(
                    new InboundMessage(message, CanonicalPayload.hash(body, json.mapper)));
        }
        return request;
    }

    @Override
    protected void writeInternal(Object body, HttpOutputMessage output) {
        throw new UnsupportedOperationException();
    }
}
