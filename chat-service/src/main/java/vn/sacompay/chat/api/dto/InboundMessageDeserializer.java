package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;

import vn.sacompay.chat.support.*;

import java.io.IOException;
import java.util.Set;

/** Strict wire adapter: JSON coercion is never used for customer supplied values. */
public final class InboundMessageDeserializer extends JsonDeserializer<InboundMessage> {
    @Override
    public InboundMessage deserialize(JsonParser parser, DeserializationContext context)
            throws IOException {
        JsonNode root = parser.getCodec().readTree(parser);
        fields(root, Set.of("client_msg_id", "type", "text", "language", "image", "action"));
        String type = string(root, "type", true);
        MessageType messageType;
        try {
            messageType = MessageType.valueOf(type);
        } catch (RuntimeException e) {
            throw ApiException.bad("Loại tin nhắn không hợp lệ.");
        }
        MessageRequest request =
                new MessageRequest(
                        string(root, "client_msg_id", true),
                        messageType,
                        string(root, "text", false),
                        string(root, "language", false),
                        image(root.get("image")),
                        action(root.get("action")));
        return new InboundMessage(
                request, CanonicalPayload.hash(root, (ObjectMapper) parser.getCodec()));
    }

    private static ImageInput image(JsonNode value) {
        if (value == null || value.isNull()) return null;
        if (!value.isObject()) throw ApiException.bad("Ảnh không hợp lệ.");
        if (!exactFields(value, Set.of("media_type", "data_base64"))
                || !value.path("media_type").isTextual()
                || !value.path("data_base64").isTextual())
            throw new ApiException(415, "UNSUPPORTED_IMAGE", "Ảnh không được hỗ trợ.", false);
        return new ImageInput(
                value.get("media_type").textValue(), value.get("data_base64").textValue());
    }

    private static ActionInput action(JsonNode value) {
        if (value == null || value.isNull()) return null;
        fields(value, Set.of("type", "draft_id", "version", "option_ref", "changes"));
        String type = string(value, "type", false);
        ActionType actionType = null;
        if (type != null) {
            try {
                actionType = ActionType.valueOf(type);
            } catch (RuntimeException e) {
                throw ApiException.bad("Hành động không hợp lệ.");
            }
        }
        JsonNode version = value.get("version");
        if (version == null || !version.isIntegralNumber() || !version.canConvertToInt())
            throw ApiException.bad("Phiên bản phiếu không hợp lệ.");
        if (actionType == ActionType.EDIT_DRAFT) {
            if (!exactFields(value, Set.of("type", "draft_id", "version", "changes")))
                throw ApiException.bad("Hành động không hợp lệ.");
        } else if (value.has("changes")) throw ApiException.bad("Hành động không hợp lệ.");
        return new ActionInput(
                actionType,
                string(value, "draft_id", true),
                version.intValue(),
                string(value, "option_ref", false),
                changes(value.get("changes")));
    }

    private static DraftChanges changes(JsonNode value) {
        if (value == null) return null;
        fields(
                value,
                Set.of(
                        "bank_code",
                        "account_no",
                        "amount",
                        "reference",
                        "source_account_ref",
                        "phone_number"));
        value.fields()
                .forEachRemaining(
                        entry -> {
                            if (entry.getValue().isNull())
                                throw ApiException.bad("Thông tin sửa phiếu không hợp lệ.");
                        });
        Long amount = null;
        if (value.has("amount")) {
            JsonNode number = value.get("amount");
            if (!number.isIntegralNumber() || !number.canConvertToLong())
                throw ApiException.bad("Số tiền không hợp lệ.");
            amount = number.longValue();
        }
        return new DraftChanges(
                string(value, "bank_code", false),
                string(value, "account_no", false),
                amount,
                string(value, "reference", false),
                string(value, "source_account_ref", false),
                string(value, "phone_number", false));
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
        value.fieldNames()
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
