package vn.sacompay.chat.banking;

import static org.assertj.core.api.Assertions.*;
import tools.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import vn.sacompay.chat.support.Json;
import vn.sacompay.chat.demo.Fixtures;
import vn.sacompay.chat.demo.BankingClient;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

class ExternalBankingClientsTest {
    private final Json json = new Json(new ObjectMapper());

    @Test
    void separatesEndpointsAndCredentialsAndEncodesAuthenticatedOwner() throws Exception {
        var accountQuery = new AtomicReference<String>();
        var beneQuery = new AtomicReference<String>();
        var accountKey = new AtomicReference<String>();
        var beneKey = new AtomicReference<String>();
        var bank =
                server(
                        "/mock/banking/v1/accounts",
                        "{\"data\":[{\"ref\":\"src\",\"display\":\"Source\",\"available_balance\":123}]}",
                        200,
                        accountQuery,
                        accountKey);
        var bene =
                server(
                        "/mock/banking/v1/beneficiaries",
                        "{\"data\":[{\"display_name\":\"Me\",\"bank_code\":\"970436\",\"account_no\":\"001234\",\"name\":\"Saved name\"}]}",
                        200,
                        beneQuery,
                        beneKey);
        try {
            var accounts =
                    new BankInfoClient(json, url(bank), "account-key", 1000).accounts("alice +1");
            var saved =
                    new BeneClient(json, url(bene), "bene-key", 1000).beneficiaries("bob&other=1");
            assertThat(accounts.getFirst().balance()).isEqualTo(123);
            assertThat(saved.getFirst().recipient().account()).isEqualTo("001234");
            assertThat(accountKey.get()).isEqualTo("account-key");
            assertThat(beneKey.get()).isEqualTo("bene-key");
            assertThat(accountQuery.get()).isEqualTo("customer_id=alice+%2B1");
            assertThat(beneQuery.get()).isEqualTo("customer_id=bob%26other%3D1");
            var data =
                    new Fixtures(
                            "sacompay",
                            new BankingClient(json, "", "unused", 1000),
                            new BankInfoClient(json, url(bank), "account-key", 1000),
                            new BeneClient(json, url(bene), "bene-key", 1000));
            assertThat(data.sources("alice").getFirst().ref()).isEqualTo("src");
            assertThat(data.matchingRecipients("bob", "Me").getFirst().account())
                    .isEqualTo("001234");
            assertThat(accountQuery.get()).isEqualTo("customer_id=alice");
            assertThat(beneQuery.get()).isEqualTo("customer_id=bob");
        } finally {
            bank.stop(0);
            bene.stop(0);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"123\"", "1.5", "-1", "9223372036854775808", "null"})
    void rejectsInvalidBalance(String balance) throws Exception {
        var server =
                server(
                        "/mock/banking/v1/accounts",
                        "{\"data\":[{\"ref\":\"src\",\"display\":\"Source\",\"available_balance\":"
                                + balance
                                + "}]}",
                        200,
                        new AtomicReference<>(),
                        new AtomicReference<>());
        try {
            assertThatThrownBy(
                            () ->
                                    new BankInfoClient(json, url(server), "key", 1000)
                                            .accounts("alice"))
                    .isInstanceOf(BankingFailure.class);
        } finally {
            server.stop(0);
        }
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"data\":null}",
                "{\"data\":{}}",
                "{\"data\":[{\"display_name\":\"Me\",\"bank_code\":\"970436\",\"account_no\":1234,\"name\":\"Saved\"}]}",
                "{\"data\":[{\"display_name\":\"Me\",\"bank_code\":\"970436\",\"account_no\":\"bad\",\"name\":\"Saved\"}]}"
            })
    void rejectsMalformedBeneficiaries(String body) throws Exception {
        var server =
                server(
                        "/mock/banking/v1/beneficiaries",
                        body,
                        200,
                        new AtomicReference<>(),
                        new AtomicReference<>());
        try {
            assertThatThrownBy(
                            () ->
                                    new BeneClient(json, url(server), "key", 1000)
                                            .beneficiaries("alice"))
                    .isInstanceOf(BankingFailure.class);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void allowsEmptyListsButNeverConvertsHttpErrorsToFixtures() throws Exception {
        var empty =
                server(
                        "/mock/banking/v1",
                        "{\"data\":[]}",
                        200,
                        new AtomicReference<>(),
                        new AtomicReference<>());
        var failed =
                server(
                        "/mock/banking/v1",
                        "{\"data\":[]}",
                        503,
                        new AtomicReference<>(),
                        new AtomicReference<>());
        try {
            assertThat(new BankInfoClient(json, url(empty), "key", 1000).accounts("alice"))
                    .isEmpty();
            assertThat(new BeneClient(json, url(empty), "key", 1000).beneficiaries("alice"))
                    .isEmpty();
            assertThatThrownBy(
                            () ->
                                    new BankInfoClient(json, url(failed), "key", 1000)
                                            .accounts("alice"))
                    .isInstanceOf(BankingFailure.class);
            assertThatThrownBy(
                            () ->
                                    new BeneClient(json, url(failed), "key", 1000)
                                            .beneficiaries("alice"))
                    .isInstanceOf(BankingFailure.class);
        } finally {
            empty.stop(0);
            failed.stop(0);
        }
    }

    private static String url(HttpServer server) {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private static HttpServer server(
            String path,
            String body,
            int status,
            AtomicReference<String> query,
            AtomicReference<String> key)
            throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(
                path,
                exchange -> {
                    query.set(exchange.getRequestURI().getRawQuery());
                    key.set(exchange.getRequestHeaders().getFirst("X-Internal-Key"));
                    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(status, bytes.length);
                    exchange.getResponseBody().write(bytes);
                    exchange.close();
                });
        server.start();
        return server;
    }
}
