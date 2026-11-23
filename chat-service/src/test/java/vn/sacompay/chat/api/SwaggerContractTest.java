package vn.sacompay.chat.api;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.core.io.ClassPathResource;

@SpringBootTest(
        properties =
                "spring.datasource.url=jdbc:h2:mem:swagger;MODE=Oracle;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("local")
class SwaggerContractTest {
    @Autowired
    org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping mappings;

    @Test
    void messageRoutesUseOneCanonicalContract() {
        var messageRoutes =
                mappings.getHandlerMethods().entrySet().stream()
                        .filter(entry -> entry.getValue().getBeanType() == ChatController.class)
                        .flatMap(entry -> entry.getKey().getPatternValues().stream())
                        .filter(path -> path.contains("/messages"))
                        .distinct()
                        .toList();
        assertThat(messageRoutes).containsExactly("/sami/v1/chats/{chat}/messages");
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @Test
    void publishesCanonicalContractWithRealSchemasAndBearerAuth() throws Exception {
        var response =
                mvc.perform(get("/v3/api-docs"))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse();
        var actual = normalize(json.readTree(response.getContentAsString()));
        var expected =
                normalize(
                        json.readTree(
                                new ClassPathResource("openapi/chat-service.openapi.json")
                                        .getInputStream()));
        assertThat(actual.path("openapi").asText()).startsWith("3.1");
        assertThat(actual.path("paths").size()).isEqualTo(expected.path("paths").size());
        assertThat(actual.path("components")).isEqualTo(expected.path("components"));
        for (var paths = expected.path("paths").fields(); paths.hasNext(); ) {
            var path = paths.next();
            for (var operations = path.getValue().fields(); operations.hasNext(); ) {
                var operation = operations.next();
                assertThat(
                                actual.path("paths")
                                        .path(path.getKey())
                                        .path(operation.getKey())
                                        .path("requestBody"))
                        .isEqualTo(operation.getValue().path("requestBody"));
                assertThat(
                                actual.path("paths")
                                        .path(path.getKey())
                                        .path(operation.getKey())
                                        .path("responses"))
                        .isEqualTo(operation.getValue().path("responses"));
            }
        }
        assertThat(
                        actual.path("components")
                                .path("securitySchemes")
                                .path("bearerAuth")
                                .path("scheme")
                                .asText())
                .isEqualTo("bearer");
        assertThat(actual.path("paths").has("/internal/ai/v1/answer")).isFalse();
        mvc.perform(get("/sami/v1/demo/catalog")).andExpect(status().isUnauthorized());
    }

    @Test
    void swaggerResourcesAndYamlAreAvailable() throws Exception {
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs.yaml")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs/swagger-config")).andExpect(status().isOk());
    }

    // Required properties are a set; Swagger sorts them and omits empty sets.
    private com.fasterxml.jackson.databind.JsonNode normalize(
            com.fasterxml.jackson.databind.JsonNode input) {
        var node = input.deepCopy();
        if (node.isObject()) {
            var object = (com.fasterxml.jackson.databind.node.ObjectNode) node;
            var names = new java.util.ArrayList<String>();
            object.fieldNames().forEachRemaining(names::add);
            for (String name : names) {
                if (name.equals("required") && object.path(name).isArray()) {
                    var values = new java.util.ArrayList<String>();
                    object.path(name).forEach(v -> values.add(v.asText()));
                    if (values.isEmpty()) object.remove(name);
                    else {
                        java.util.Collections.sort(values);
                        var array = object.putArray(name);
                        values.forEach(array::add);
                    }
                } else object.set(name, normalize(object.get(name)));
            }
        } else if (node.isArray()) {
            var array = (com.fasterxml.jackson.databind.node.ArrayNode) node;
            for (int i = 0; i < array.size(); i++) array.set(i, normalize(array.get(i)));
        }
        return node;
    }
}
