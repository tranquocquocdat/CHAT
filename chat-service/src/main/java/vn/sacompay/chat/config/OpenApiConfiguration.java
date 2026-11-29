package vn.sacompay.chat.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;
import java.util.Arrays;

/** Public replacement for the unavailable internal API-documentation starter. */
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
        var info =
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
                .servers(
                        java.util.List.of(
                                new io.swagger.v3.oas.models.servers.Server()
                                        .url("/")
                                        .description("Current Chat Service origin")))
                .components(
                        new Components()
                                .addSecuritySchemes(
                                        "bearerAuth",
                                        new SecurityScheme()
                                                .type(SecurityScheme.Type.HTTP)
                                                .scheme("bearer")
                                                .description(
                                                        "Local/demo: demo-alice, demo-bob, demo-empty or demo-duplicate.")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
