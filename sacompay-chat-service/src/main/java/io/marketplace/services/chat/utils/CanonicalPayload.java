package io.marketplace.services.chat.utils;

import tools.jackson.databind.*;
import tools.jackson.databind.node.*;

import java.util.*;

public final class CanonicalPayload {
    private CanonicalPayload() {}

    public static String hash(JsonNode value, ObjectMapper mapper) {
        try {
            return Hashing.sha256(mapper.writeValueAsString(canonical(value)));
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
