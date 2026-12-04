package io.marketplace.services.chat.utils;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import tools.jackson.databind.*;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class Json {
    public final ObjectMapper mapper;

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
