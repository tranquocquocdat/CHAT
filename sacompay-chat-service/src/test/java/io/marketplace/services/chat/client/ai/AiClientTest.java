package io.marketplace.services.chat.client.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;

import io.marketplace.services.chat.client.ai.AiClient.Answer;
import io.marketplace.services.chat.model.api.ImageInput;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.utils.Json;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

class AiClientTest {
    private static MessageRequest text(String value) {
        return new MessageRequest("client", MessageRequest.TypeEnum.TEXT).text(value).image(null);
    }

    @Test
    void imageWithoutCaptionSendsAnEmptyTextStringRequiredByAzure() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        AtomicReference<JsonNode> received = new AtomicReference<JsonNode>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(
                "/internal/ai/v1/understand",
                exchange -> {
                    JsonNode input = mapper.readTree(exchange.getRequestBody());
                    received.set(input);
                    boolean validText = input.path("message").path("text").isString();
                    ObjectNode output = mapper.createObjectNode();
                    output.put("schema_version", 1);
                    output.put("request_id", input.path("request_id").asString());
                    output.put("intent", "transfer.domestic");
                    output.put("relation", "new");
                    output.put("change_type", "fill");
                    output.put("language", "vi");
                    output.putObject("fields");
                    output.putArray("bank_resolutions")
                            .addObject()
                            .put("bankCode", "970436")
                            .put("status", "resolved")
                            .put("account_no", "0012345678")
                            .put("directory_version", 1)
                            .putArray("evidence")
                            .addObject()
                            .put("source_type", "image_text")
                            .put("source_id", "img_A")
                            .put("value", "VCB");
                    output.putObject("meta").put("prompt_version", "azure-contract");
                    byte[] bytes = mapper.writeValueAsBytes(output);
                    exchange.sendResponseHeaders(validText ? 200 : 400, bytes.length);
                    exchange.getResponseBody().write(bytes);
                    exchange.close();
                });
        server.start();
        try {
            AiClient client =
                    new AiClient(
                            new Json(mapper),
                            "http://127.0.0.1:" + server.getAddress().getPort(),
                            "test-key",
                            1000);
            Answer answer =
                    client.understand(
                            "turn",
                            new MessageRequest("client", MessageRequest.TypeEnum.IMAGE)
                                    .text(null)
                                    .image(
                                            new ImageInput(
                                                    ImageInput.MediaTypeEnum.fromValue("image/png"),
                                                    "fixture")),
                            null);
            assertThat(answer.failed()).isFalse();
            assertThat(answer.body().bank_resolutions().getFirst().bankCode()).isEqualTo("970436");
            assertThat(answer.body().bank_resolutions().getFirst().account_no())
                    .isEqualTo("0012345678");
            assertThat(received.get().path("message").path("text").asString()).isEmpty();
            assertThat(received.get().path("message").path("image").path("data_base64").asString())
                    .isEqualTo("fixture");
            assertThat(received.get().path("message").path("image").path("image_id").asString())
                    .isNotBlank();
            assertThat(received.get().path("message").path("image").has("qr")).isFalse();
            assertThat(received.get().path("message").path("image").propertyNames().iterator())
                    .toIterable()
                    .containsExactlyInAnyOrder("image_id", "media_type", "data_base64");

        } finally {
            server.stop(0);
        }
    }

    @Test
    void bindsTypedPayloadAndClassifiesHttpErrors() throws Exception {
        AtomicReference<String> mode = new AtomicReference<>("version");
        ObjectMapper mapper = new ObjectMapper();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(
                "/internal/ai/v1/understand",
                exchange -> {
                    JsonNode input = mapper.readTree(exchange.getRequestBody());
                    ObjectNode output = mapper.createObjectNode();
                    output.put("schema_version", 1);
                    output.put("request_id", input.path("request_id").asString());
                    output.put("intent", "transfer.domestic");
                    output.put("relation", "new");
                    output.put("change_type", "fill");
                    output.put("language", "vi");
                    output.putObject("meta").put("prompt_version", "fixture");
                    output.putObject("fields");
                    if (mode.get().equals("version")) {
                        output.put("schema_version", "1");
                    }
                    if (mode.get().equals("language")) {
                        output.remove("language");
                    }
                    if (mode.get().equals("fields")) {
                        output.putArray("fields");
                    }
                    if (mode.get().startsWith("amount-")) {
                        ObjectNode candidate =
                                output.withObject("fields")
                                        .putArray("amount")
                                        .addObject()
                                        .put("evidence", "500k")
                                        .put("from", "text");
                        switch (mode.get()) {
                            case "amount-string" -> candidate.put("value", "500000");
                            case "amount-fraction" -> candidate.put("value", 500000.5);
                            case "amount-overflow" ->
                                    candidate.put("value", new BigInteger("9223372036854775808"));
                        }
                    }
                    if (mode.get().equals("account-number")
                            || mode.get().equals("topup-irrelevant")) {
                        output.withObject("fields")
                                .putArray("account_no")
                                .addObject()
                                .put("value", 123456)
                                .put("evidence", "123456")
                                .put("from", "text");
                    }
                    if (mode.get().equals("topup-irrelevant")) {
                        output.put("intent", "mobile.topup");
                    }
                    if (mode.get().equals("extension")) {
                        output.put("future_field", true);
                        output.withObject("meta").put("latency_ms", 5);
                        output.put("objection", true);
                        output.put("secondary", "ignored");
                        output.put("needs", false);
                        output.withObject("fields").put("recipient_name_on_image", 13);
                    }
                    if (mode.get().equals("disabled-intent")) {
                        output.put("intent", "account.inquiry");
                    }
                    int status =
                            mode.get().equals("http-invalid-content-type")
                                    ? 429
                                    : mode.get().startsWith("http-")
                                            ? Integer.parseInt(mode.get().substring(5))
                                            : 200;
                    byte[] bytes =
                            switch (mode.get()) {
                                case "invalid-json" -> "{".getBytes(StandardCharsets.UTF_8);
                                case "empty-body" -> new byte[0];
                                case "null-body" -> "null".getBytes(StandardCharsets.UTF_8);
                                default -> mapper.writeValueAsBytes(output);
                            };
                    exchange.getResponseHeaders()
                            .set(
                                    "Content-Type",
                                    mode.get().equals("http-invalid-content-type")
                                            ? "unknown"
                                            : "application/json");
                    exchange.sendResponseHeaders(status, bytes.length);
                    exchange.getResponseBody().write(bytes);
                    exchange.close();
                });
        server.start();
        try {
            AiClient client =
                    new AiClient(
                            new Json(mapper),
                            "http://127.0.0.1:" + server.getAddress().getPort(),
                            "key",
                            1000);
            for (String invalid :
                    List.of(
                            "fields",
                            "amount-overflow",
                            "invalid-json",
                            "empty-body",
                            "null-body")) {
                mode.set(invalid);
                assertThat(client.understand("t", text("500k"), null).error())
                        .as(invalid)
                        .isEqualTo("AI_OUTPUT_INVALID");
            }
            for (String trusted :
                    List.of(
                            "version",
                            "language",
                            "disabled-intent",
                            "amount-string",
                            "amount-fraction",
                            "account-number",
                            "topup-irrelevant")) {
                mode.set(trusted);
                assertThat(client.understand("t", text("500k"), null).failed())
                        .as(trusted)
                        .isFalse();
            }
            mode.set("extension");
            assertThat(client.understand("t", text("500k"), null).failed()).isFalse();
            mode.set("http-invalid-content-type");
            assertThat(client.understand("t", text("500k"), null).error())
                    .isEqualTo("AI_RATE_LIMITED");
            for (Entry<Integer, String> error :
                    Map.of(
                                    400, "AI_BAD_REQUEST",
                                    401, "AI_UNAUTHORIZED",
                                    413, "AI_IMAGE_TOO_LARGE",
                                    422, "AI_OUTPUT_INVALID",
                                    429, "AI_RATE_LIMITED",
                                    504, "AI_TIMEOUT",
                                    503, "AI_UNAVAILABLE",
                                    201, "AI_UNAVAILABLE",
                                    302, "AI_UNAVAILABLE")
                            .entrySet()) {
                mode.set("http-" + error.getKey());
                assertThat(client.understand("t", text("500k"), null).error())
                        .as("HTTP %s", error.getKey())
                        .isEqualTo(error.getValue());
            }
        } finally {
            server.stop(0);
        }
    }

    @Test
    void shortHttpDeadlineReturnsRecoverableFailureWithoutInventingFields() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
        server.setExecutor(workers);
        server.createContext(
                "/internal/ai/v1/understand",
                exchange -> {
                    try {
                        Thread.sleep(400);
                        exchange.sendResponseHeaders(503, -1);
                    } catch (Exception ignored) {
                    } finally {
                        exchange.close();
                    }
                });
        server.start();
        try {
            AiClient client =
                    new AiClient(
                            new Json(new ObjectMapper()),
                            "http://127.0.0.1:" + server.getAddress().getPort(),
                            "demo-internal-key",
                            75);
            AiClient.Answer answer = client.understand("turn-timeout", text("mock:timeout"), null);
            assertThat(answer.error()).isEqualTo("AI_TIMEOUT");
            assertThat(answer.body()).isNull();
        } finally {
            server.stop(0);
            workers.close();
        }
    }

    @Test
    void slowResponseBodyHonorsConfiguredTimeout() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
        server.setExecutor(workers);
        server.createContext(
                "/internal/ai/v1/understand",
                exchange -> {
                    JsonNode input = mapper.readTree(exchange.getRequestBody());
                    byte[] bytes =
                            """
                            {"schema_version":1,"request_id":"%s","intent":"unknown",
                             "relation":"other","change_type":"none","language":"vi",
                             "fields":{},"meta":{"prompt_version":"fixture"}}
                            """
                                    .formatted(input.path("request_id").asString())
                                    .getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, bytes.length);
                    try {
                        if (input.path("message").path("text").asString().equals("slow-body")) {
                            exchange.getResponseBody().write(bytes, 0, 1);
                            exchange.getResponseBody().flush();
                            Thread.sleep(600);
                            exchange.getResponseBody().write(bytes, 1, bytes.length - 1);
                        } else {
                            exchange.getResponseBody().write(bytes);
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } catch (java.io.IOException ignored) {
                        // The client can close the response when its deadline expires.
                    } finally {
                        exchange.close();
                    }
                });
        server.start();
        try {
            AiClient client =
                    new AiClient(
                            new Json(mapper),
                            "http://127.0.0.1:" + server.getAddress().getPort(),
                            "test-key",
                            200);
            assertThat(client.understand("warmup", text("warmup"), null).failed()).isFalse();
            Answer answer = client.understand("slow", text("slow-body"), null);
            assertThat(answer.error()).isEqualTo("AI_TIMEOUT");
            assertThat(answer.body()).isNull();
        } finally {
            server.stop(0);
            workers.close();
        }
    }

    @Test
    void mismatchedRequestIdentityIsRejectedBeforeCandidatesAreRead() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(
                "/internal/ai/v1/understand",
                exchange -> {
                    byte[] bytes =
                            "{\"schema_version\":1,\"request_id\":\"wrong\",\"intent\":\"transfer.domestic\",\"relation\":\"new\",\"change_type\":\"fill\",\"language\":\"vi\",\"meta\":{\"prompt_version\":\"fixture\"},\"fields\":{\"amount\":[{\"value\":500000,\"evidence\":\"500k\",\"from\":\"text\"}]}}"
                                    .getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, bytes.length);
                    exchange.getResponseBody().write(bytes);
                    exchange.close();
                });
        server.start();
        try {
            AiClient client =
                    new AiClient(
                            new Json(new ObjectMapper()),
                            "http://127.0.0.1:" + server.getAddress().getPort(),
                            "demo-internal-key",
                            1000);
            assertThat(client.understand("turn-wrong", text("500k"), null).error())
                    .isEqualTo("AI_OUTPUT_INVALID");
        } finally {
            server.stop(0);
        }
    }
}
