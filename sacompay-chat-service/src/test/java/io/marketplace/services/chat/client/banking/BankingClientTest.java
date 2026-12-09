package io.marketplace.services.chat.client.banking;

import static org.assertj.core.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;

import io.marketplace.services.chat.client.banking.mock.Fixtures;
import io.marketplace.services.chat.client.banking.response.Recipient;
import io.marketplace.services.chat.common.exception.BankingFailure;
import io.marketplace.services.chat.utils.Json;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

class BankingClientTest {
    @ParameterizedTest
    @ValueSource(strings = {"\"123456\"", "123456.5", "9223372036854775808", "null"})
    void cannotDecodeUnrepresentableBalancesWithoutUsingFixtures(String balance) throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(
                "/mock/banking/v1/accounts",
                exchange -> {
                    byte[] bytes =
                            ("{\"data\":[{\"ref\":\"source-demo\",\"display\":\"HTTP source\","
                                            + "\"available_balance\":"
                                            + balance
                                            + "}]}")
                                    .getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(200, bytes.length);
                    exchange.getResponseBody().write(bytes);
                    exchange.close();
                });
        server.start();
        try {
            BankingClient client =
                    new BankingClient(
                            new Json(new ObjectMapper()),
                            "http://127.0.0.1:" + server.getAddress().getPort(),
                            "test-key",
                            1000);
            assertThatThrownBy(
                            () ->
                                    new Fixtures(
                                                    "sacompay",
                                                    client,
                                                    new FixtureBankInfoClient(
                                                            new Json(mapper),
                                                            "http://127.0.0.1:"
                                                                    + server.getAddress().getPort(),
                                                            "test-key",
                                                            1000),
                                                    new FixtureBeneClient(
                                                            new Json(mapper),
                                                            "http://127.0.0.1:"
                                                                    + server.getAddress().getPort(),
                                                            "test-key",
                                                            1000))
                                            .accounts("demo-alice"))
                    .isInstanceOf(RuntimeException.class);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void facadeReadsHttpDataAndNeverFallsBackWhenTheServerFails() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        AtomicBoolean fail = new AtomicBoolean();
        ArrayList<String> calls = new ArrayList<String>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(
                "/mock/banking/v1",
                exchange -> {
                    calls.add(exchange.getRequestURI().getPath());
                    assertThat(exchange.getRequestHeaders().getFirst("X-Internal-Key"))
                            .isEqualTo("test-key");
                    String path = exchange.getRequestURI().getPath();
                    int status = fail.get() ? 503 : 200;
                    Object data = List.of();
                    if (path.endsWith("/banks")) {
                        data =
                                List.of(
                                        Map.of(
                                                "code",
                                                "970436",
                                                "provider_code",
                                                "VCB",
                                                "name",
                                                "HTTP BANK",
                                                "description",
                                                "Test bank",
                                                "aliases",
                                                List.of("vcb", "970436"),
                                                "supported",
                                                true));
                    }
                    if (path.endsWith("/accounts")) {
                        data =
                                List.of(
                                        Map.of(
                                                "ref",
                                                "source-demo",
                                                "display",
                                                "HTTP source",
                                                "available_balance",
                                                123456));
                    }
                    if (path.endsWith("/beneficiaries")
                            && !exchange.getRequestURI().getQuery().contains("demo-empty")) {
                        data =
                                List.of(
                                        Map.of(
                                                "display_name",
                                                "Mẹ",
                                                "name",
                                                "Saved name",
                                                "bank_code",
                                                "970436",
                                                "account_no",
                                                "001234"));
                    }
                    if (path.endsWith("/name-inquiry")) {
                        JsonNode body = mapper.readTree(exchange.getRequestBody());
                        if (!body.path("account_no").asString().equals("001234")) {
                            status = 404;
                        }
                        data =
                                Map.of(
                                        "bank_code",
                                        "970436",
                                        "account_no",
                                        "001234",
                                        "name",
                                        "HTTP VERIFIED NAME");
                    }
                    byte[] bytes = mapper.writeValueAsBytes(Map.of("data", data));
                    exchange.sendResponseHeaders(status, bytes.length);
                    exchange.getResponseBody().write(bytes);
                    exchange.close();
                });
        server.start();
        try {
            BankingClient client =
                    new BankingClient(
                            new Json(mapper),
                            "http://127.0.0.1:" + server.getAddress().getPort(),
                            "test-key",
                            1000);
            Fixtures fixtures =
                    new Fixtures(
                            "sacompay",
                            client,
                            new FixtureBankInfoClient(
                                    new Json(mapper),
                                    "http://127.0.0.1:" + server.getAddress().getPort(),
                                    "test-key",
                                    1000),
                            new FixtureBeneClient(
                                    new Json(mapper),
                                    "http://127.0.0.1:" + server.getAddress().getPort(),
                                    "test-key",
                                    1000));
            assertThat(fixtures.bankName("VCB")).isEqualTo("HTTP BANK");
            assertThat(fixtures.bankCode("vcb")).isEqualTo("970436");
            assertThat(fixtures.accounts("demo-alice").getFirst().balance()).isEqualTo(123456L);
            assertThat(fixtures.matchingRecipients("demo-alice", "chuyển mẹ"))
                    .extracting(Recipient::account)
                    .containsExactly("001234");
            assertThat(fixtures.matchingRecipients("demo-empty", "mẹ")).isEmpty();
            assertThat(fixtures.lookup("970436", "001234").name()).isEqualTo("HTTP VERIFIED NAME");
            assertThat(fixtures.lookup("970436", "000000")).isNull();
            fail.set(true);
            assertThatThrownBy(() -> fixtures.lookup("970436", "001234"))
                    .isInstanceOf(BankingClient.Failure.class);
            assertThatThrownBy(() -> fixtures.accounts("demo-alice"))
                    .isInstanceOf(BankingFailure.class);
            assertThat(calls)
                    .anyMatch(path -> path.endsWith("/accounts"))
                    .anyMatch(path -> path.endsWith("/banks"))
                    .anyMatch(path -> path.endsWith("/beneficiaries"))
                    .anyMatch(path -> path.endsWith("/name-inquiry"));
        } finally {
            server.stop(0);
        }
    }
}
