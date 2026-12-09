package io.marketplace.services.chat.client.banking;

import static org.assertj.core.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;

import io.marketplace.services.chat.client.banking.mock.Fixtures;
import io.marketplace.services.chat.client.banking.response.Beneficiary;
import io.marketplace.services.chat.client.banking.response.FundingAccountOption;
import io.marketplace.services.chat.common.exception.BankingFailure;
import io.marketplace.services.chat.utils.Json;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import tools.jackson.databind.ObjectMapper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

class ExternalBankingClientsTest {
    private final Json json = new Json(new ObjectMapper());

    @Test
    void separatesEndpointsAndCredentialsAndEncodesAuthenticatedOwner() throws Exception {
        AtomicReference<String> accountQuery = new AtomicReference<String>();
        AtomicReference<String> beneQuery = new AtomicReference<String>();
        AtomicReference<String> accountKey = new AtomicReference<String>();
        AtomicReference<String> beneKey = new AtomicReference<String>();
        HttpServer bank =
                server(
                        "/mock/banking/v1/accounts",
                        "{\"data\":[{\"ref\":\"src\",\"display\":\"Source\",\"available_balance\":123}]}",
                        200,
                        accountQuery,
                        accountKey);
        HttpServer bene =
                server(
                        "/mock/banking/v1/beneficiaries",
                        "{\"data\":[{\"display_name\":\"Me\",\"bank_code\":\"970436\",\"account_no\":\"001234\",\"name\":\"Saved name\"}]}",
                        200,
                        beneQuery,
                        beneKey);
        try {
            List<FundingAccountOption> accounts =
                    new FixtureBankInfoClient(json, url(bank), "account-key", 1000)
                            .accounts("alice +1");
            List<Beneficiary> saved =
                    new FixtureBeneClient(json, url(bene), "bene-key", 1000)
                            .beneficiaries("bob&other=1");
            assertThat(accounts.getFirst().balance()).isEqualTo(123);
            assertThat(saved.getFirst().recipient().account()).isEqualTo("001234");
            assertThat(accountKey.get()).isEqualTo("account-key");
            assertThat(beneKey.get()).isEqualTo("bene-key");
            assertThat(accountQuery.get()).isEqualTo("customer_id=alice+%2B1");
            assertThat(beneQuery.get()).isEqualTo("customer_id=bob%26other%3D1");
            Fixtures data =
                    new Fixtures(
                            "sacompay",
                            new BankingClient(json, "", "unused", 1000),
                            new FixtureBankInfoClient(json, url(bank), "account-key", 1000),
                            new FixtureBeneClient(json, url(bene), "bene-key", 1000));
            assertThat(data.accounts("alice").getFirst().ref()).isEqualTo("src");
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
    @ValueSource(strings = {"0", "123", "9999999999"})
    void mapsBalanceFromBankInfo(String balance) throws Exception {
        HttpServer server =
                server(
                        "/mock/banking/v1/accounts",
                        "{\"data\":[{\"ref\":\"src\",\"display\":\"Source\",\"available_balance\":"
                                + balance
                                + "}]}",
                        200,
                        new AtomicReference<>(),
                        new AtomicReference<>());
        try {
            assertThat(
                            new FixtureBankInfoClient(json, url(server), "key", 1000)
                                    .accounts("alice")
                                    .getFirst()
                                    .balance())
                    .isEqualTo(Long.parseLong(balance));
        } finally {
            server.stop(0);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"data\":null}", "{\"data\":{}}"})
    void rejectsMalformedBankingEnvelopes(String body) throws Exception {
        HttpServer server =
                server(
                        "/mock/banking/v1/beneficiaries",
                        body,
                        200,
                        new AtomicReference<>(),
                        new AtomicReference<>());
        try {
            assertThatThrownBy(
                            () ->
                                    new FixtureBeneClient(json, url(server), "key", 1000)
                                            .beneficiaries("alice"))
                    .isInstanceOf(BankingFailure.class);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void allowsEmptyListsButNeverConvertsHttpErrorsToFixtures() throws Exception {
        HttpServer empty =
                server(
                        "/mock/banking/v1",
                        "{\"data\":[]}",
                        200,
                        new AtomicReference<>(),
                        new AtomicReference<>());
        HttpServer failed =
                server(
                        "/mock/banking/v1",
                        "{\"data\":[]}",
                        503,
                        new AtomicReference<>(),
                        new AtomicReference<>());
        try {
            assertThat(new FixtureBankInfoClient(json, url(empty), "key", 1000).accounts("alice"))
                    .isEmpty();
            assertThat(new FixtureBeneClient(json, url(empty), "key", 1000).beneficiaries("alice"))
                    .isEmpty();
            assertThatThrownBy(
                            () ->
                                    new FixtureBankInfoClient(json, url(failed), "key", 1000)
                                            .accounts("alice"))
                    .isInstanceOf(BankingFailure.class);
            assertThatThrownBy(
                            () ->
                                    new FixtureBeneClient(json, url(failed), "key", 1000)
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
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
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
