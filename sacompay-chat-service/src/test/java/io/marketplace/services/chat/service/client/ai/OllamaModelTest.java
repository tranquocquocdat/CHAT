package io.marketplace.services.chat.service.client.ai;

import com.sun.net.httpserver.HttpServer;
import io.marketplace.services.chat.model.ai.UnderstandRequest;
import io.marketplace.services.chat.model.ai.UnderstandResponse;
import io.marketplace.services.chat.utils.Json;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

class OllamaModelTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final Json json = new Json(mapper);
    private final AtomicReference<JsonNode> received = new AtomicReference<>();
    private final AtomicReference<String> internalKey = new AtomicReference<>();
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private final AtomicReference<String> requestId = new AtomicReference<>();
    private final AtomicReference<String> method = new AtomicReference<>();
    private final AtomicReference<String> path = new AtomicReference<>();
    private ObjectNode output;
    private HttpServer server;

    @BeforeEach
    void startServer() throws Exception {
        output = mapper.createObjectNode();
        output.put("schema_version", 1);
        output.put("request_id", "request");
        output.put("language", "vi");
        output.put("intent", "transfer.domestic");
        output.put("relation", "new");
        output.put("change_type", "fill");
        output.putObject("fields");
        output.putObject("meta").put("prompt_version", "test");
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(
                "/",
                exchange -> {
                    received.set(mapper.readTree(exchange.getRequestBody()));
                    internalKey.set(exchange.getRequestHeaders().getFirst("X-Internal-Key"));
                    authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                    requestId.set(exchange.getRequestHeaders().getFirst("X-Request-Id"));
                    method.set(exchange.getRequestMethod());
                    path.set(exchange.getRequestURI().getPath());
                    byte[] bytes =
                            mapper.writeValueAsBytes(
                                    path.get().equals("/api/chat")
                                            ? Map.of(
                                                    "message",
                                                    Map.of("content", json.write(output)))
                                            : output);
                    exchange.sendResponseHeaders(200, bytes.length);
                    exchange.getResponseBody().write(bytes);
                    exchange.close();
                });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void sendsNativeChatProtocolWithoutAzureCredentials() {
        call("500k", null);
        assertThat(path.get()).isEqualTo("/api/chat");
        assertThat(method.get()).isEqualTo("POST");
        assertThat(received.get().path("model").asText()).isEqualTo("qwen2.5:3b");
        assertThat(received.get().path("stream").asBoolean()).isFalse();
        JsonNode schema = received.get().path("format");
        assertThat(schema.path("type").asText()).isEqualTo("object");
        assertThat(schema.path("required"))
                .contains(
                        mapper.valueToTree("intent"),
                        mapper.valueToTree("relation"),
                        mapper.valueToTree("change_type"),
                        mapper.valueToTree("fields"));
        assertThat(schema.path("properties").path("fields").path("type").asText())
                .isEqualTo("object");
        assertThat(
                        schema.path("properties")
                                .path("fields")
                                .path("properties")
                                .path("amount")
                                .path("items")
                                .path("properties")
                                .path("value")
                                .path("type")
                                .asText())
                .isEqualTo("integer");
        assertThat(received.get().path("options").path("temperature").isNumber()).isTrue();
        assertThat(received.get().path("options").path("temperature").asDouble()).isZero();
        assertThat(internalKey.get()).isNull();
        assertThat(authorization.get()).isNull();
        assertThat(requestId.get()).isNull();
        assertThat(received.get().path("messages").get(0).path("content").asText())
                .contains("mobile.topup", "phone_number", "task_state");
    }

    @Test
    void sendsImageBytesAsNativeImagesWithoutEmbeddingThemInText() throws Exception {
        var image = Map.<String, Object>of("media_type", "image/png", "data_base64", "aW1hZ2U=");
        call("", image);
        JsonNode user = received.get().path("messages").get(1);
        assertThat(user.path("images").path(0).asText()).isEqualTo("aW1hZ2U=");
        assertThat(user.path("content").asText()).doesNotContain("aW1hZ2U=", "data_base64");
        JsonNode content = mapper.readTree(user.path("content").asText());
        assertThat(content.path("message").path("image").path("media_type").asText())
                .isEqualTo("image/png");
        assertThat(image).containsEntry("data_base64", "aW1hZ2U=");
        assertThat(content.path("message").path("image").has("qr")).isFalse();
    }

    @Test
    void preservesAllCanonicalAmountCandidatesAndTheirEvidence() {
        output.withObject("fields")
                .putArray("amount")
                .addObject()
                .put("value", 500000)
                .put("evidence", "500k")
                .put("from", "text");
        output.withObject("fields")
                .withArray("amount")
                .addObject()
                .put("value", 600000)
                .put("evidence", "600k")
                .put("from", "text");
        var candidates = call("500k hay 600k", null).fields().amount();
        assertThat(candidates).hasSize(2);
        assertThat(candidates)
                .extracting(UnderstandResponse.Candidate::evidence)
                .containsExactly("500k", "600k");
        assertThat(candidates)
                .extracting(UnderstandResponse.Candidate::value)
                .containsExactly(500000L, 600000L);
    }

    @Test
    void preservesImageEvidenceAndOrigin() {
        output.withObject("fields")
                .putArray("amount")
                .addObject()
                .put("value", 500000)
                .put("evidence", "500k")
                .put("from", "image");
        output.putObject("image").put("status", "OK").put("description", "So tien 500k");
        var candidate = call("", Map.of("data_base64", "aW1hZ2U=")).fields().amount().getFirst();
        assertThat(candidate.evidence()).isEqualTo("500k");
        assertThat(candidate.from()).isEqualTo("image");
    }

    @Test
    void doesNotReplaceInvalidEvidenceWithUserText() {
        output.withObject("fields")
                .putArray("amount")
                .addObject()
                .put("value", 500000)
                .put("evidence", "invented")
                .put("from", "text");
        assertThat(call("500k", null).fields().amount().getFirst().evidence())
                .isEqualTo("invented");
    }

    @Test
    void doesNotInventAnAmountForAnEmptyCandidateArray() {
        output.withObject("fields").putArray("amount");
        assertThat(call("500k", null).fields().amount()).isEmpty();
    }

    @Test
    void doesNotInventAnAmountForNullOutput() {
        output.withObject("fields").putNull("amount");
        assertThat(call("500k", null).fields().amount()).isEmpty();
    }

    @Test
    void doesNotInventAnAmountForUnparseableOutput() {
        output.withObject("fields").put("amount", "not a monetary value");
        assertThat(call("500k", null).fields().amount()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"1.5k,1500", "'1,5k',1500", "1tr25,1250000", "1tr2,1200000", "500k,500000"})
    void normalizesLegacyScalarAmountsExactly(String text, long amount) {
        output.withObject("fields").put("amount", text);
        output.putObject("evidence").put("amount", text);
        var candidate = call(text, null).fields().amount().getFirst();
        assertThat(candidate.value()).isEqualTo(amount);
        assertThat(candidate.evidence()).isEqualTo(text);
        assertThat(candidate.from()).isEqualTo("text");
    }

    @Test
    void supportsTopupIntentAndPhoneCandidates() {
        output.put("intent", "mobile.topup");
        output.withObject("fields")
                .putArray("phone_number")
                .addObject()
                .put("value", "0901234567")
                .put("evidence", "0901234567")
                .put("from", "text");
        output.withObject("fields").put("amount", "100k");
        var result = call("nap 100k cho 0901234567", null);
        assertThat(result.intent()).isEqualTo("mobile.topup");
        assertThat(result.fields().phoneNumber().getFirst().value()).isEqualTo("0901234567");
        assertThat(result.fields().amount().getFirst().value()).isEqualTo(100000L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"intent", "relation", "change_type"})
    void leavesAbsentBusinessFieldsForRoutingWithoutInventingDefaults(String field)
            throws Exception {
        output.remove(field);
        var result = call("500k", null);
        assertThat(
                        switch (field) {
                            case "intent" -> result.intent();
                            case "relation" -> result.relation();
                            default -> result.change_type();
                        })
                .isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"contract", "azure"})
    void keepsContractProtocolAndHeadersForAzureAndLegacyName(String provider) {
        model(provider).call(new UnderstandModel.Request(payload("500k", null)));
        assertThat(path.get()).isEqualTo("/internal/ai/v1/understand");
        assertThat(internalKey.get()).isEqualTo("azure-key");
        assertThat(requestId.get()).isEqualTo("request");
        assertThat(received.get().path("message").path("text").asText()).isEqualTo("500k");
        assertThat(received.get().has("model")).isFalse();
    }

    @Test
    void rejectsUnsupportedProviderBeforeMakingRequests() {
        assertThatThrownBy(() -> model("olllama")).isInstanceOf(IllegalArgumentException.class);
    }

    private UnderstandResponse call(String text, Map<String, Object> image) {
        return model("ollama")
                .call(new UnderstandModel.Request(payload(text, image)))
                .getResult()
                .getOutput();
    }

    private UnderstandModel model(String provider) {
        return new UnderstandModel(
                json,
                "http://127.0.0.1:" + server.getAddress().getPort(),
                "azure-key",
                2000,
                provider,
                null);
    }

    private UnderstandRequest payload(String text, Map<String, Object> image) {
        return new UnderstandRequest(
                1,
                "request",
                "turn",
                "vi",
                List.of("transfer.domestic", "mobile.topup", "unknown"),
                new UnderstandRequest.Message(
                        text,
                        image == null
                                ? null
                                : mapper.convertValue(image, UnderstandRequest.Image.class)),
                null,
                new UnderstandRequest.History("", List.of()));
    }
}
