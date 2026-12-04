package io.marketplace.services.chat.utils;

import tools.jackson.databind.*;
import tools.jackson.databind.node.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Hash the original JSON shape, before defaults or DTO null omission can change it. */
public final class CanonicalPayload {
    private CanonicalPayload() {}

    public static String hash(JsonNode value, ObjectMapper mapper) {
        try {
            return HexFormat.of()
                    .formatHex(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(
                                            mapper.writeValueAsString(canonical(value))
                                                    .getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static JsonNode canonical(JsonNode value) {
        if (value.isObject()) {
            ObjectNode sorted = JsonNodeFactory.instance.objectNode();
            List<String> fields = new ArrayList<>();
            value.propertyNames().iterator().forEachRemaining(fields::add);
            Collections.sort(fields);
            fields.forEach(field -> sorted.set(field, canonical(value.get(field))));
            return sorted;
        }
        if (value.isArray()) {
            ArrayNode result = JsonNodeFactory.instance.arrayNode();
            value.forEach(item -> result.add(canonical(item)));
            return result;
        }
        return value;
    }
}
