package io.marketplace.services.chat.common.request;

import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.exception.ErrorCode;
import io.marketplace.services.chat.common.exception.LocalizedApiException;
import io.marketplace.services.chat.model.api.ImageInput;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.utils.CanonicalPayload;

import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.*;
import tools.jackson.databind.json.JsonMapper;

import java.util.Set;

public final class InboundMessageDeserializer extends ValueDeserializer<InboundMessage> {
    @Override
    public InboundMessage deserialize(JsonParser parser, DeserializationContext context)
            throws JacksonException {
        JsonNode root = context.readTree(parser);
        fields(
                root,
                Set.of(
                        "clientMessageId",
                        "type",
                        ChatProtocol.TEXT_PROPERTY,
                        "language",
                        ChatProtocol.IMAGE_PROPERTY));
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
        return new InboundMessage(request, CanonicalPayload.hash(root, JsonMapper.shared()));
    }

    private static ImageInput image(JsonNode value) {
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isObject()) {
            throw LocalizedApiException.badRequest("wire.invalid_image");
        }
        if (!exactFields(value, Set.of("mediaType", "dataBase64"))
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
                ImageInput.MediaTypeEnum.fromValue(value.get("mediaType").textValue()),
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
}
