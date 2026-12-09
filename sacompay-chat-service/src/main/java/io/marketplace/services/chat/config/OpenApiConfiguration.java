package io.marketplace.services.chat.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;

import org.springdoc.core.customizers.GlobalOpenApiCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

@Configuration
@PropertySource("classpath:META-INF/sami-api.properties")
public class OpenApiConfiguration {
    @Bean
    OpenAPI chatOpenApi(
            @Value("${api.name}") String name,
            @Value("${api.version}") String version,
            @Value("${api.groupName}") String group,
            @Value("${api.iconName}") String icon,
            @Value("${api.tags}") String tags,
            @Value("${is.api}") boolean api) {
        Info info =
                new Info()
                        .title(name)
                        .version(version)
                        .description(
                                "Chat orchestration for transfer and mobile topup review drafts. No real financial execution.");
        info.addExtension("x-api-group-name", group);
        info.addExtension("x-api-icon-name", icon);
        info.addExtension("x-api-tags", Arrays.stream(tags.split(",")).map(String::strip).toList());
        info.addExtension("x-is-api", api);
        return new OpenAPI()
                .info(info)
                .servers(List.of(new Server().url("/").description("Current Chat Service origin")))
                .components(
                        new Components()
                                .addSecuritySchemes(
                                        "bearerAuth",
                                        new SecurityScheme()
                                                .type(SecurityScheme.Type.HTTP)
                                                .scheme("bearer")
                                                .description(
                                                        "Verified AccessToken carrying the authenticated customerId.")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }

    @Bean
    GlobalOpenApiCustomizer nullableReferences() {
        return api -> {
            if (api.getComponents() != null && api.getComponents().getSchemas() != null) {
                api.getComponents().getSchemas().values().forEach(OpenApiConfiguration::normalize);
            }
        };
    }

    private static void normalize(Schema<?> schema) {
        if (schema == null) {
            return;
        }
        boolean nullable =
                Boolean.TRUE.equals(schema.getNullable())
                        || schema.getTypes() != null && schema.getTypes().contains("null");
        if (nullable && (schema.get$ref() != null || schema.getOneOf() != null)) {
            Schema<Object> value = new Schema<>();
            value.set$ref(schema.get$ref());
            value.setOneOf(schema.getOneOf());
            schema.set$ref(null);
            schema.setOneOf(null);
            schema.setType(null);
            schema.setTypes(null);
            schema.setNullable(null);
            Schema<Object> nullValue = new Schema<>();
            nullValue.setTypes(Set.of("null"));
            schema.setAnyOf(List.of(value, nullValue));
        }
        if (schema.getProperties() != null) {
            schema.getProperties().values().forEach(OpenApiConfiguration::normalize);
        }
        normalize(schema.getItems());
        if (schema.getOneOf() != null) {
            schema.getOneOf().forEach(OpenApiConfiguration::normalize);
        }
        if (schema.getAnyOf() != null) {
            schema.getAnyOf().forEach(OpenApiConfiguration::normalize);
        }
        if (schema.getAllOf() != null) {
            schema.getAllOf().forEach(OpenApiConfiguration::normalize);
        }
    }
}
