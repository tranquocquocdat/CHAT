package io.marketplace.services.chat.utils;

import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.*;

@Component
public class Json {
    public final ObjectMapper mapper;

    public Json(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public String write(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public JsonNode node(String value) {
        try {
            return mapper.readTree(value);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static String id() {
        return UUID.randomUUID().toString();
    }
}
