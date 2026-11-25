package vn.sacompay.chat.demo;

import com.fasterxml.jackson.databind.JsonNode;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import vn.sacompay.chat.model.SourceAccountOption;
import vn.sacompay.chat.support.DraftField;
import vn.sacompay.chat.support.IntegrationContract;
import vn.sacompay.chat.support.Json;
import vn.sacompay.chat.topup.TopupCatalog;
import vn.sacompay.chat.topup.TopupLimits;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.function.Function;

/** HTTP boundary for the four demo banking APIs. It never sends AI credentials. */
@Component
@Profile({"local", "demo"})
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

    boolean enabled() {
        return !baseUrl.isBlank();
    }

    synchronized List<SacompayCatalog.Bank> banks() {
        if (directory != null) return directory;
        List<SacompayCatalog.Bank> banks =
                request(IntegrationContract.BANKS_PATH, null, false, BankingClient::readBanks);
        if (banks.isEmpty()) throw new Failure("Empty banking directory");
        directory = List.copyOf(banks);
        return directory;
    }

    SacompayCatalog.Bank bank(String value) {
        if (value == null) return null;
        String alias = SacompayCatalog.bankAlias(value);
        return banks().stream()
                .filter(bank -> bank.aliases().contains(alias))
                .findFirst()
                .orElse(null);
    }

    List<SacompayCatalog.Saved> beneficiaries(String owner) {
        return request(
                IntegrationContract.BENEFICIARIES_QUERY + encode(owner),
                null,
                false,
                BankingClient::readBeneficiaries);
    }

    List<SourceAccountOption> accounts(String owner) {
        return request(
                IntegrationContract.ACCOUNTS_QUERY + encode(owner),
                null,
                false,
                BankingClient::readAccounts);
    }

    Fixtures.Recipient lookup(String bank, String account) {
        Fixtures.Recipient result =
                request(
                        IntegrationContract.NAME_INQUIRY_PATH,
                        new NameInquiryRequest(bank, account),
                        true,
                        node ->
                                new Fixtures.Recipient(
                                        text(node, DraftField.BANK_CODE),
                                        text(node, DraftField.ACCOUNT_NO),
                                        text(node, "name")));
        if (result == null) return null;
        if (!bank.equals(result.bank()) || !account.equals(result.account()))
            throw new Failure("Banking inquiry returned another account");
        return result;
    }

    public TopupCatalog topupCatalog() {
        try {
            return requestAt(
                    IntegrationContract.TOPUP_SETTINGS_PATH, null, false, TopupCatalog::parse);
        } catch (Failure e) {
            return TopupCatalog.defaults();
        }
    }

    public TopupLimits topupLimits(String owner) {
        return request(
                IntegrationContract.LIMITS_QUERY
                        + encode(owner)
                        + IntegrationContract.TOPUP_SERVICE_QUERY,
                null,
                false,
                data ->
                        new TopupLimits(
                                number(data, "per_transaction_limit"),
                                Math.max(
                                        0,
                                        number(data, "daily_limit") - number(data, "daily_used"))));
    }

    private record NameInquiryRequest(String bank_code, String account_no) {}

    private <T> T request(
            String path,
            NameInquiryRequest body,
            boolean notFoundAllowed,
            Function<JsonNode, T> decode) {
        return requestAt(IntegrationContract.BANKING_PREFIX + path, body, notFoundAllowed, decode);
    }

    private <T> T requestAt(
            String path,
            NameInquiryRequest body,
            boolean notFoundAllowed,
            Function<JsonNode, T> decode) {
        try {
            var builder =
                    HttpRequest.newBuilder(URI.create(baseUrl + path))
                            .timeout(timeout)
                            .header(IntegrationContract.INTERNAL_KEY_HEADER, key)
                            .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE);
            if (body == null) builder.GET();
            else
                builder.header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .POST(HttpRequest.BodyPublishers.ofString(json.write(body)));
            var response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 404 && notFoundAllowed) return null;
            if (response.statusCode() != 200)
                throw new Failure("Banking HTTP " + response.statusCode());
            JsonNode data = json.node(response.body()).get("data");
            if (data == null || data.isNull()) throw new Failure("Missing banking data");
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
        if (!node.isArray()) throw new Failure("Invalid banking list");
        return node;
    }

    private static List<SacompayCatalog.Bank> readBanks(JsonNode data) {
        List<SacompayCatalog.Bank> banks = new ArrayList<>();
        for (JsonNode item : array(data)) {
            Set<String> aliases = new HashSet<>();
            for (JsonNode alias : array(item.path("aliases"))) {
                if (!alias.isTextual()) throw new Failure("Invalid banking alias");
                aliases.add(alias.textValue());
            }
            if (!item.path("supported").isBoolean())
                throw new Failure("Invalid banking support flag");
            banks.add(
                    new SacompayCatalog.Bank(
                            text(item, "code"),
                            text(item, DraftField.PROVIDER_CODE),
                            text(item, "name"),
                            item.path("description").asText(),
                            Set.copyOf(aliases),
                            item.path("supported").booleanValue()));
        }
        return List.copyOf(banks);
    }

    private static List<SacompayCatalog.Saved> readBeneficiaries(JsonNode data) {
        List<SacompayCatalog.Saved> saved = new ArrayList<>();
        for (JsonNode item : array(data))
            saved.add(
                    new SacompayCatalog.Saved(
                            text(item, "display_name"),
                            new Fixtures.Recipient(
                                    text(item, DraftField.BANK_CODE),
                                    text(item, DraftField.ACCOUNT_NO),
                                    text(item, "name"))));
        return List.copyOf(saved);
    }

    private static List<SourceAccountOption> readAccounts(JsonNode data) {
        List<SourceAccountOption> accounts = new ArrayList<>();
        for (JsonNode item : array(data)) {
            JsonNode balance = item.path("available_balance");
            if (!balance.isIntegralNumber() || !balance.canConvertToLong())
                throw new Failure("Invalid banking balance");
            accounts.add(
                    new SourceAccountOption(
                            text(item, "ref"), text(item, "display"), balance.longValue()));
        }
        return List.copyOf(accounts);
    }

    private static String text(JsonNode node, String name) {
        if (!node.path(name).isTextual() || node.path(name).asText().isBlank())
            throw new Failure("Invalid banking field " + name);
        return node.path(name).asText();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static long number(JsonNode data, String field) {
        JsonNode value = data.path(field);
        if (!value.isIntegralNumber() || !value.canConvertToLong() || value.longValue() < 0)
            throw new Failure("Invalid banking limit " + field);
        return value.longValue();
    }
}
