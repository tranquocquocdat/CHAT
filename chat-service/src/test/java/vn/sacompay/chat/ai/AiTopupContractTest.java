package vn.sacompay.chat.ai;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.*;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.Test;

import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.support.Json;

import java.net.InetSocketAddress;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

class AiTopupContractTest {
    @Test
    void enablesTopupAndPreservesPhoneAndTaskContext() throws Exception {
        var mapper = new ObjectMapper();
        var sent = new AtomicReference<JsonNode>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(
                "/internal/ai/v1/understand",
                exchange -> {
                    var request = mapper.readTree(exchange.getRequestBody());
                    sent.set(request);
                    var response =
                            mapper.readTree(
                                    """
                {"schema_version":1,"intent":"mobile.topup","relation":"continue",
                 "change_type":"fill","language":"vi","fields":{
                   "phone_number":[{"value":"0981234567","evidence":"0981234567","from":"text"}],
                   "amount":[{"value":50000,"evidence":"50k","from":"text"}]},
                 "secondary":[],"meta":{"prompt_version":"understand.v5"}}
                """);
                    ((com.fasterxml.jackson.databind.node.ObjectNode) response)
                            .put("request_id", request.path("request_id").asText());
                    byte[] bytes = mapper.writeValueAsBytes(response);
                    exchange.sendResponseHeaders(200, bytes.length);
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
                            "demo",
                            1000);
            var draft = new LinkedHashMap<String, Object>();
            draft.put("draft_id", "d");
            draft.put("version", 2);
            draft.put("status", "PENDING_INPUT");
            draft.put("_task_type", "mobile.topup");
            draft.put("missing_fields", List.of("phone_number"));
            draft.put("field_states", Map.of("phone_number", "missing", "amount", "filled"));
            draft.put("source_account", Map.of("ref", "private-source"));
            var answer =
                    client.understand(
                            "t", Map.of("text", "0981234567", "type", "TEXT"), draft, null);
            assertThat(answer.failed()).isFalse();
            assertThat(answer.body().candidates("phone_number")).hasSize(1);
            assertThat(sent.get().path("intents_enabled").toString()).contains("mobile.topup");
            assertThat(sent.get().path("task_state").path("task_type").asText())
                    .isEqualTo("mobile.topup");
            assertThat(sent.get().path("task_state").path("fields").has("phone_number")).isTrue();
            assertThat(sent.get().toString()).doesNotContain("private-source");
        } finally {
            server.stop(0);
        }
    }
}
