package io.marketplace.services.chat.common.request;

import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.constant.ErrorCode;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.model.api.ImageInput;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.utils.CanonicalPayload;
import java.util.Set;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.*;
import tools.jackson.databind.json.JsonMapper;

/** Strict wire adapter: JSON coercion is never used for customer supplied values. */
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
            throw ApiException.bad("Loại tin nhắn không hợp lệ.");
        }
        MessageRequest request =
                new MessageRequest(string(root, "clientMessageId", true), messageType)
                        .text(string(root, ChatProtocol.TEXT_PROPERTY, false))
                        .language(string(root, "language", false))
                        .image(image(root.get(ChatProtocol.IMAGE_PROPERTY)));
        return new InboundMessage(request, CanonicalPayload.hash(root, JsonMapper.shared()));
    }

    private static ImageInput image(JsonNode value) {
        if (value == null || value.isNull()) return null;
        if (!value.isObject()) throw ApiException.bad("Ảnh không hợp lệ.");
        if (!exactFields(value, Set.of("mediaType", "dataBase64"))
                || !value.path("mediaType").isTextual()
                || !value.path("dataBase64").isTextual()
                || !Set.of("image/png", "image/jpeg").contains(value.path("mediaType").asText()))
            throw new ApiException(
                    ErrorCode.UNSUPPORTED_MEDIA_TYPE,
                    ErrorCode.UNSUPPORTED_IMAGE,
                    "Ảnh không được hỗ trợ.",
                    false);
        return new ImageInput(
                ImageInput.MediaTypeEnum.fromValue(value.get("mediaType").textValue()),
                value.get("dataBase64").textValue());
    }

    private static String string(JsonNode value, String field, boolean required) {
        JsonNode item = value.get(field);
        if (item == null || item.isNull()) {
            if (required) throw ApiException.bad("Thiếu thông tin bắt buộc.");
            return null;
        }
        if (!item.isTextual()) throw ApiException.bad("Thông tin không đúng kiểu dữ liệu.");
        return item.textValue();
    }

    private static void fields(JsonNode value, Set<String> allowed) {
        if (value == null || !value.isObject()) throw ApiException.bad("JSON không hợp lệ.");
        value.propertyNames()
                .iterator()
                .forEachRemaining(
                        field -> {
                            if (!allowed.contains(field))
                                throw ApiException.bad("Trường dữ liệu không được hỗ trợ.");
                        });
    }

    private static boolean exactFields(JsonNode value, Set<String> expected) {
        if (!value.isObject() || value.size() != expected.size()) return false;
        return expected.stream().allMatch(value::has);
    }
}
