package vn.sacompay.chat.config;

import io.swagger.v3.core.util.Json31;
import io.swagger.v3.oas.models.OpenAPI;
import java.io.IOException;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

/** The checked-in contract is authoritative for Map-based REST bodies and polymorphic blocks. */
@Configuration
public class OpenApiConfiguration {
    @Bean
    OpenApiCustomizer canonicalChatContract() throws IOException {
        byte[] source;
        try (var input =
                new ClassPathResource("openapi/chat-service.openapi.json").getInputStream()) {
            source = input.readAllBytes();
        }
        return generated -> {
            try {
                OpenAPI contract = Json31.mapper().readValue(source, OpenAPI.class);
                generated.setOpenapi(contract.getOpenapi());
                generated.setInfo(contract.getInfo());
                generated.setPaths(contract.getPaths());
                generated.setComponents(contract.getComponents());
                generated.setSecurity(contract.getSecurity());
                generated.setServers(contract.getServers());
                generated.setTags(contract.getTags());
            } catch (IOException e) {
                throw new IllegalStateException("Cannot load canonical Chat OpenAPI", e);
            }
        };
    }
}
