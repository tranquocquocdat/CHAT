package io.marketplace.services.chat.client.banking;

import io.marketplace.services.chat.client.banking.mock.SacompayCatalog;
import io.marketplace.services.chat.client.banking.mock.TestTopupCatalog;
import io.marketplace.services.chat.client.banking.request.NameInquiryRequest;
import io.marketplace.services.chat.client.banking.response.Recipient;
import io.marketplace.services.chat.client.banking.response.TopupCatalog;
import io.marketplace.services.chat.client.banking.response.TopupLimits;
import io.marketplace.services.chat.common.constant.DraftField;
import io.marketplace.services.chat.common.constant.IntegrationContract;
import io.marketplace.services.chat.common.constant.MockBankingContract;
import io.marketplace.services.chat.utils.Json;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.net.http.HttpRequest.Builder;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.function.Function;

/**
 * HTTP boundary for demo directory, name inquiry and topup settings. It never sends AI credentials.
 */
@Component
@Profile({"local", "demo", "debug"})
public class BankingClient {
    public static final class Failure extends RuntimeException {
        Failure(String message) {
            super(message);
        }
    }

    private final Json json;
    private final String baseUrl;
    private final String key;
    private final Duration timeout;
    private final HttpClient http;
    private volatile List<SacompayCatalog.Bank> directory;

    public BankingClient(
            Json json,
            @Value("${chat.banking-url:${BANKING_BASE_URL:}}") String baseUrl,
            @Value("${BANKING_MOCK_KEY:demo-banking-key}") String key,
            @Value("${BANKING_TIMEOUT_MS:2000}") long timeoutMs) {
        this.json = json;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.key = key;
        this.timeout = Duration.ofMillis(timeoutMs);
        this.http = HttpClient.newBuilder().connectTimeout(timeout).build();
    }

    public boolean enabled() {
        return !baseUrl.isBlank();
    }

    public synchronized List<SacompayCatalog.Bank> banks() {
        if (directory != null) {
            return directory;
        }
        List<SacompayCatalog.Bank> banks =
                request(MockBankingContract.BANKS_PATH, null, false, BankingClient::readBanks);
        if (banks.isEmpty()) {
            throw new Failure("Empty banking directory");
        }
        directory = List.copyOf(banks);
        return directory;
    }

    public SacompayCatalog.Bank bank(String value) {
        if (value == null) {
            return null;
        }
        String alias = SacompayCatalog.bankAlias(value);
        return banks().stream()
                .filter(bank -> bank.aliases().contains(alias))
                .findFirst()
                .orElse(null);
    }

    public Recipient lookup(String bank, String account) {
        Recipient result =
                request(
                        MockBankingContract.NAME_INQUIRY_PATH,
                        new NameInquiryRequest(bank, account),
                        true,
                        node ->
                                new Recipient(
                                        text(node, DraftField.BANK_CODE),
                                        text(node, DraftField.ACCOUNT_NO),
                                        text(node, "name")));
        if (result == null) {
            return null;
        }
        if (!bank.equals(result.bank()) || !account.equals(result.account())) {
            throw new Failure("Banking inquiry returned another account");
        }
        return result;
    }

    public TopupCatalog topupCatalog() {
        return requestAt(
                IntegrationContract.TOPUP_SETTINGS_PATH, null, false, TestTopupCatalog::parse);
    }

    public TopupLimits topupLimits(String customerId) {
        return request(
                MockBankingContract.LIMITS_QUERY
                        + encode(customerId)
                        + MockBankingContract.TOPUP_SERVICE_QUERY,
                null,
                false,
                data ->
                        new TopupLimits(
                                number(data, "per_transaction_limit"),
                                Math.max(
                                        0,
                                        number(data, "daily_limit") - number(data, "daily_used"))));
    }

    private <T> T request(
            String path,
            NameInquiryRequest body,
            boolean notFoundAllowed,
            Function<JsonNode, T> decode) {
        return requestAt(MockBankingContract.BANKING_PREFIX + path, body, notFoundAllowed, decode);
    }

    private <T> T requestAt(
            String path,
            NameInquiryRequest body,
            boolean notFoundAllowed,
            Function<JsonNode, T> decode) {
        try {
            Builder builder =
                    HttpRequest.newBuilder(URI.create(baseUrl + path))
                            .timeout(timeout)
                            .header(IntegrationContract.INTERNAL_KEY_HEADER, key)
                            .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE);
            if (body == null) {
                builder.GET();
            } else {
                builder.header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .POST(HttpRequest.BodyPublishers.ofString(json.write(body)));
            }
            HttpResponse<String> response =
                    http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 404 && notFoundAllowed) {
                return null;
            }
            if (response.statusCode() != 200) {
                throw new Failure("Banking HTTP " + response.statusCode());
            }
            JsonNode data = json.node(response.body()).get("data");
            if (data == null || data.isNull()) {
                throw new Failure("Missing banking data");
            }
            return decode.apply(data);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Failure("Banking request interrupted");
        } catch (Failure e) {
            throw e;
        } catch (Exception e) {
            throw new Failure("Banking request failed");
        }
    }

    private static JsonNode array(JsonNode node) {
        if (!node.isArray()) {
            throw new Failure("Invalid banking list");
        }
        return node;
    }

    private static List<SacompayCatalog.Bank> readBanks(JsonNode data) {
        List<SacompayCatalog.Bank> banks = new ArrayList<>();
        for (JsonNode item : array(data)) {
            Set<String> aliases = new HashSet<>();
            for (JsonNode alias : array(item.path("aliases"))) {
                aliases.add(alias.stringValue());
            }
            banks.add(
                    new SacompayCatalog.Bank(
                            text(item, "code"),
                            text(item, DraftField.PROVIDER_CODE),
                            text(item, "name"),
                            item.path("description").asString(),
                            Set.copyOf(aliases),
                            item.path("supported").booleanValue()));
        }
        return List.copyOf(banks);
    }

    private static String text(JsonNode node, String name) {
        return node.path(name).asString();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static long number(JsonNode data, String field) {
        JsonNode value = data.path(field);
        return value.longValue();
    }
}
