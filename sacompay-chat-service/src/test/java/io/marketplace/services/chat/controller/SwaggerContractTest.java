package io.marketplace.services.chat.controller;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import io.swagger.v3.core.util.Yaml;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@SpringBootTest(
        properties =
                "spring.datasource.url=jdbc:h2:mem:swagger;MODE=Oracle;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles({"local", "h2"})
class SwaggerContractTest {

    @Autowired MockMvc mvc;

    @Autowired ObjectMapper json;

    @Autowired RequestMappingHandlerMapping mappings;

    @Test
    void mobileSchemaUsesCamelCaseAtEveryLevel() throws Exception {
        String yaml =
                mvc.perform(get("/api.yaml"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(StandardCharsets.UTF_8);
        assertThat(yaml)
                .contains(
                        "clientMessageId:",
                        "draftId:",
                        "missingFields:",
                        "mediaType:",
                        "nextCursor:");
        assertThat(yaml).doesNotContain("client_msg_id:", "draft_id:");
    }

    @Test
    void messageRoutesAreOwnedOnlyByTheGeneratedController() {
        List<String> handlers =
                mappings.getHandlerMethods().entrySet().stream()
                        .filter(
                                entry ->
                                        entry.getKey()
                                                .getPatternValues()
                                                .contains("/sami/v1/chats/{chat}/messages"))
                        .map(entry -> entry.getValue().getBeanType().getName())
                        .distinct()
                        .toList();
        assertThat(handlers).containsExactly("io.marketplace.services.chat.api.ChatApiController");
    }

    @Test
    void packagedYamlDefinesAllWireModelsAndRoutes() throws Exception {
        String yaml =
                mvc.perform(get("/api.yaml"))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(StandardCharsets.UTF_8);
        Map<?, ?> spec = Yaml.mapper().readValue(yaml, Map.class);
        assertThat(spec.get("openapi")).isEqualTo("3.0.3");
        assertThat(map(spec.get("info")).get("title")).isEqualTo("SAMI Chat Service");
        Map<?, ?> paths = map(spec.get("paths"));
        assertContainsKeys(
                paths, "/sami/v1/chats", "/sami/v1/chats/{chat}", "/sami/v1/chats/{chat}/messages");
        assertThat(paths.containsKey("/sami/v1/demo/catalog")).isFalse();
        Map<?, ?> components = map(spec.get("components"));
        Map<?, ?> schemas = map(components.get("schemas"));
        Map<?, ?> messageProperties = map(map(schemas.get("MessageRequest")).get("properties"));
        assertThat(map(messageProperties.get("text")).get("nullable")).isEqualTo(true);
        assertThat(map(messageProperties.get("text")).get("type")).isEqualTo("string");
        Map<?, ?> chatMessageProperties = map(map(schemas.get("ChatMessage")).get("properties"));
        assertThat(map(chatMessageProperties.get("draft")).get("nullable")).isEqualTo(true);
        assertContainsKeys(
                map(components.get("schemas")),
                "MessageRequest",
                "SendResponse",
                "OpenChatResponse",
                "HistoryPage",
                "TransferDraft",
                "TopupDraft",
                "ErrorResponse");
        Map<?, ?> sendPath = map(paths.get("/sami/v1/chats/{chat}/messages"));
        Map<?, ?> send = map(sendPath.get("post"));
        assertContainsKeys(
                map(send.get("responses")), "200", "400", "401", "404", "409", "413", "415", "503");
        Map<?, ?> requestBody = map(send.get("requestBody"));
        Map<?, ?> content = map(requestBody.get("content"));
        Map<?, ?> requestSchema = map(map(content.get("application/json")).get("schema"));
        assertThat(requestSchema.get("$ref").toString()).endsWith("/MessageRequest");
        assertThat(yaml).doesNotContain("payload_hash", "InboundMessage");
        for (Object schema : map(components.get("schemas")).keySet()) {
            assertThat(Class.forName("io.marketplace.services.chat.model.api." + schema))
                    .isNotNull();
        }
        mvc.perform(get("/sami/v1/demo/catalog")).andExpect(status().isOk());
    }

    private static Map<?, ?> map(Object value) {
        if (value instanceof Map<?, ?> result) {
            return result;
        }
        throw new AssertionError("Expected OpenAPI object but got " + value);
    }

    private static void assertContainsKeys(Map<?, ?> actual, String... expected) {
        for (String key : expected) {
            assertThat(actual.containsKey(key)).as("OpenAPI key %s", key).isTrue();
        }
    }

    @Test
    void swaggerUsesTheSourceSpecAndGeneratedModelsAreCompiled() throws Exception {
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        String config =
                mvc.perform(get("/v3/api-docs/swagger-config"))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        assertThat(json.readTree(config).path("url").asString()).isEqualTo("/api.yaml");
        for (String name :
                new String[] {
                    "MessageRequest", "SendResponse", "ChatMessage", "TransferDraft", "TopupDraft"
                }) {
            assertThat(Class.forName("io.marketplace.services.chat.model.api." + name)).isNotNull();
        }
        assertThat(Class.forName("io.marketplace.services.chat.api.ChatApiDelegate")).isInterface();
        assertThat(Class.forName("io.marketplace.services.chat.api.ApiUtil")).isNotNull();
    }

    @Test
    void publicMessageSchemaDoesNotExposeSequence() throws Exception {
        String yaml =
                mvc.perform(get("/api.yaml"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(StandardCharsets.UTF_8);
        Map<?, ?> schemas =
                map(map(Yaml.mapper().readValue(yaml, Map.class).get("components")).get("schemas"));
        assertThat(map(map(schemas.get("ChatMessage")).get("properties")).containsKey("sequence"))
                .isFalse();
    }
}
