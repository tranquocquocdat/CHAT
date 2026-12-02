package io.marketplace.services.chat.config;

import io.swagger.v3.oas.models.media.Schema;
import java.util.List;
import java.util.Set;
import org.springdoc.core.customizers.GlobalOpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Preserve nullable references/unions as valid JSON Schema 2020-12 in OpenAPI 3.1. */
@Configuration
public class OpenApiNullability {
    @Bean
    GlobalOpenApiCustomizer nullableReferences() {
        return api -> {
            if (api.getComponents() != null && api.getComponents().getSchemas() != null)
                api.getComponents().getSchemas().values().forEach(OpenApiNullability::normalize);
        };
    }

    private static void normalize(Schema<?> schema) {
        if (schema == null) return;
        boolean nullable =
                Boolean.TRUE.equals(schema.getNullable())
                        || schema.getTypes() != null && schema.getTypes().contains("null");
        if (nullable && (schema.get$ref() != null || schema.getOneOf() != null)) {
            var value = new Schema<>();
            value.set$ref(schema.get$ref());
            value.setOneOf(schema.getOneOf());
            schema.set$ref(null);
            schema.setOneOf(null);
            schema.setType(null);
            schema.setTypes(null);
            schema.setNullable(null);
            var nullValue = new Schema<>();
            nullValue.setTypes(Set.of("null"));
            schema.setAnyOf(List.of(value, nullValue));
        }
        if (schema.getProperties() != null)
            schema.getProperties().values().forEach(OpenApiNullability::normalize);
        normalize(schema.getItems());
        if (schema.getOneOf() != null) schema.getOneOf().forEach(OpenApiNullability::normalize);
        if (schema.getAnyOf() != null) schema.getAnyOf().forEach(OpenApiNullability::normalize);
        if (schema.getAllOf() != null) schema.getAllOf().forEach(OpenApiNullability::normalize);
    }
}
