package vn.sacompay.chat.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.Test;

import vn.sacompay.chat.api.dto.ImageInput;
import vn.sacompay.chat.api.dto.MessageRequest;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.media.VietQrDecoder;
import vn.sacompay.chat.support.Json;
import vn.sacompay.chat.support.MessageType;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

class AiClientTest {
    private static MessageRequest text(String value) {
        return new MessageRequest("client", MessageType.TEXT, value, null, null, null);
    }

    @Test
    void imageWithoutCaptionSendsAnEmptyTextStringRequiredByAzure() throws Exception {
        var mapper = new ObjectMapper();
        var received = new AtomicReference<JsonNode>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(
                "/internal/ai/v1/understand",
                exchange -> {
                    var input = mapper.readTree(exchange.getRequestBody());
                    received.set(input);
                    boolean validText = input.path("message").path("text").isTextual();
                    var output = mapper.createObjectNode();
                    output.put("schema_version", 1);
                    output.put("request_id", input.path("request_id").asText());
                    output.put("intent", "transfer.domestic");
                    output.put("relation", "new");
                    output.put("change_type", "fill");
                    output.put("language", "vi");
                    output.putObject("fields");
                    output.putObject("meta").put("prompt_version", "azure-contract");
                    byte[] bytes = mapper.writeValueAsBytes(output);
                    exchange.sendResponseHeaders(validText ? 200 : 400, bytes.length);
                    exchange.getResponseBody().write(bytes);
                    exchange.close();
                });
        server.start();
        try {
            var client =
                    new AiClient(
                            new Json(mapper),
                            new Fixtures("sacompay"),
                            "http://127.0.0.1:" + server.getAddress().getPort(),
                            "test-key",
                            1000);
            var answer =
                    client.understand(
                            "turn",
                            new MessageRequest(
                                    "client",
                                    MessageType.IMAGE,
                                    null,
                                    null,
                                    new ImageInput("image/png", "fixture"),
                                    null),
                            null,
                            new VietQrDecoder.Decoded("970436", "001234", 500000L, null, true));
            assertThat(answer.failed()).isFalse();
            assertThat(received.get().path("message").path("text").asText()).isEmpty();
            assertThat(received.get().path("message").path("image").path("data_base64").asText())
                    .isEqualTo("fixture");
            var qr = received.get().path("message").path("image").path("qr").get(0);
            assertThat(qr.path("static").isBoolean()).isTrue();
            assertThat(qr.path("static").booleanValue()).isFalse();
            assertThat(qr.has("is_static")).isFalse();
            assertThat(qr.path("parsed").path("account_no").asText()).isEqualTo("001234");
            assertThat(qr.path("parsed").path("amount").longValue()).isEqualTo(500000L);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void validatesTypesAndRequiredFieldsAndClassifiesHttpErrors() throws Exception {
        var mode = new java.util.concurrent.atomic.AtomicReference<>("version");
        var mapper = new ObjectMapper();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(
                "/internal/ai/v1/understand",
                exchange -> {
                    var input = mapper.readTree(exchange.getRequestBody());
                    var output = mapper.createObjectNode();
                    output.put("schema_version", 1);
                    output.put("request_id", input.path("request_id").asText());
                    output.put("intent", "transfer.domestic");
                    output.put("relation", "new");
                    output.put("change_type", "fill");
                    output.put("language", "vi");
                    output.putObject("meta").put("prompt_version", "fixture");
                    output.putObject("fields");
                    if (mode.get().equals("version")) output.put("schema_version", "1");
                    if (mode.get().equals("language")) output.remove("language");
                    if (mode.get().equals("fields")) output.putArray("fields");
                    if (mode.get().startsWith("amount-")) {
                        var candidate =
                                output.withObject("fields")
                                        .putArray("amount")
                                        .addObject()
                                        .put("evidence", "500k")
                                        .put("from", "text");
                        switch (mode.get()) {
                            case "amount-string" -> candidate.put("value", "500000");
                            case "amount-fraction" -> candidate.put("value", 500000.5);
                            case "amount-overflow" ->
                                    candidate.put(
                                            "value",
                                            new java.math.BigInteger("9223372036854775808"));
                        }
                    }
                    if (mode.get().equals("account-number")
                            || mode.get().equals("topup-irrelevant"))
                        output.withObject("fields")
                                .putArray("account_no")
                                .addObject()
                                .put("value", 123456)
                                .put("evidence", "123456")
                                .put("from", "text");
                    if (mode.get().equals("topup-irrelevant")) output.put("intent", "mobile.topup");
                    if (mode.get().equals("extension")) {
                        output.put("future_field", true);
                        output.withObject("meta").put("latency_ms", 5);
                    }
                    if (mode.get().equals("objection"))
                        output.putObject("objection")
                                .put("field", "amount")
                                .put("claim", "sai tiền")
                                .put("evidence", "sai tiền");
                    int status = mode.get().equals("http") ? 429 : 200;
                    byte[] bytes = mapper.writeValueAsBytes(output);
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(status, bytes.length);
                    exchange.getResponseBody().write(bytes);
                    exchange.close();
                });
        server.start();
        try {
            var client =
                    new AiClient(
                            new Json(mapper),
                            new Fixtures("legacy"),
                            "http://127.0.0.1:" + server.getAddress().getPort(),
                            "key",
                            1000);
            for (String invalid :
                    java.util.List.of(
                            "version",
                            "language",
                            "fields",
                            "amount-string",
                            "amount-fraction",
                            "amount-overflow",
                            "account-number")) {
                mode.set(invalid);
                assertThat(client.understand("t", text("500k"), null, null).error())
                        .as(invalid)
                        .isEqualTo("AI_OUTPUT_INVALID");
            }
            mode.set("topup-irrelevant");
            var pruned = client.understand("t", text("500k"), null, null);
            assertThat(pruned.failed()).isFalse();
            assertThat(pruned.body().fields().accountNo()).isEmpty();
            mode.set("extension");
            assertThat(client.understand("t", text("500k"), null, null).failed()).isFalse();
            mode.set("objection");
            assertThat(
                            client.understand("t", text("sai tiền"), null, null)
                                    .body()
                                    .objection()
                                    .field())
                    .isEqualTo("amount");
            mode.set("http");
            assertThat(client.understand("t", text("500k"), null, null).error())
                    .isEqualTo("AI_RATE_LIMITED");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void shortHttpDeadlineReturnsRecoverableFailureWithoutInventingFields() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var workers = Executors.newVirtualThreadPerTaskExecutor();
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
                            new Fixtures("legacy"),
                            "http://127.0.0.1:" + server.getAddress().getPort(),
                            "demo-internal-key",
                            75);
            AiClient.Answer answer =
                    client.understand("turn-timeout", text("mock:timeout"), null, null);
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
                            new Fixtures("legacy"),
                            "http://127.0.0.1:" + server.getAddress().getPort(),
                            "demo-internal-key",
                            1000);
            assertThat(client.understand("turn-wrong", text("500k"), null, null).error())
                    .isEqualTo("AI_OUTPUT_INVALID");
        } finally {
            server.stop(0);
        }
    }
}
