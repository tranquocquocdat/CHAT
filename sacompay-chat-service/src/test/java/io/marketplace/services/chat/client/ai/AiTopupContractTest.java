package io.marketplace.services.chat.client.ai;

import static org.assertj.core.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;

import io.marketplace.services.chat.client.banking.response.FundingAccount;
import io.marketplace.services.chat.feature.shared.DraftProgress;
import io.marketplace.services.chat.feature.topup.TopupDraftState;
import io.marketplace.services.chat.model.api.MessageRequest;
import io.marketplace.services.chat.utils.Json;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.*;
import tools.jackson.databind.node.ObjectNode;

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
                    ((ObjectNode) response).put("request_id", request.path("request_id").asText());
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
                            "http://127.0.0.1:" + server.getAddress().getPort(),
                            "demo",
                            1000);
            var draft =
                    TopupDraftState.builder()
                            .draftId("d")
                            .version(2)
                            .sourceAccount(new FundingAccount("private-source", "Private source"))
                            .progress(
                                    DraftProgress.builder()
                                            .missingFields(List.of("phone_number"))
                                            .build())
                            .build();
            var answer =
                    client.understand(
                            "t",
                            new MessageRequest("client", MessageRequest.TypeEnum.TEXT)
                                    .text("0981234567")
                                    .language(null)
                                    .image(null),
                            draft);
            assertThat(answer.failed()).isFalse();
            assertThat(answer.body().fields().phoneNumber()).hasSize(1);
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
