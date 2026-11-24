package vn.sacompay.chat.demo;

import com.fasterxml.jackson.databind.JsonNode;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import vn.sacompay.chat.support.Json;
import vn.sacompay.chat.topup.TopupCatalog;
import vn.sacompay.chat.topup.TopupLimits;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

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
        List<SacompayCatalog.Bank> banks = new ArrayList<>();
        for (JsonNode item : array(request("/banks", null, false))) {
            Set<String> aliases = new HashSet<>();
            for (JsonNode alias : item.path("aliases")) aliases.add(alias.asText());
            banks.add(
                    new SacompayCatalog.Bank(
                            text(item, "code"),
                            text(item, "provider_code"),
                            text(item, "name"),
                            item.path("description").asText(),
                            Set.copyOf(aliases),
                            item.path("supported").asBoolean()));
        }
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
        List<SacompayCatalog.Saved> saved = new ArrayList<>();
        for (JsonNode item :
                array(request("/beneficiaries?customer_id=" + encode(owner), null, false)))
            saved.add(
                    new SacompayCatalog.Saved(
                            text(item, "display_name"),
                            new Fixtures.Recipient(
                                    text(item, "bank_code"),
                                    text(item, "account_no"),
                                    text(item, "name"))));
        return List.copyOf(saved);
    }

    List<Map<String, Object>> accounts(String owner) {
        List<Map<String, Object>> accounts = new ArrayList<>();
        for (JsonNode item :
                array(request("/accounts?customer_id=" + encode(owner), null, false))) {
            if (!item.path("available_balance").isIntegralNumber())
                throw new Failure("Invalid banking balance");
            accounts.add(
                    Map.of(
                            "ref",
                            text(item, "ref"),
                            "display",
                            text(item, "display"),
                            "balance",
                            item.path("available_balance").longValue()));
        }
        return List.copyOf(accounts);
    }

    Fixtures.Recipient lookup(String bank, String account) {
        JsonNode result =
                request("/name-inquiry", Map.of("bank_code", bank, "account_no", account), true);
        if (result == null) return null;
        if (!bank.equals(text(result, "bank_code")) || !account.equals(text(result, "account_no")))
            throw new Failure("Banking inquiry returned another account");
        return new Fixtures.Recipient(bank, account, text(result, "name"));
    }

    public TopupCatalog topupCatalog() {
        try {
            return TopupCatalog.parse(
                    requestAt(
                            "/setting/data-items?groupCode=FEATURE_SETTING&parentGroupCode=GENERAL&dataKey=TOPUP_SETTING",
                            null,
                            false));
        } catch (Failure e) {
            return TopupCatalog.defaults();
        }
    }

    public TopupLimits topupLimits(String owner) {
        JsonNode data =
                request(
                        "/limits?customer_id=" + encode(owner) + "&service=mobile.topup",
                        null,
                        false);
        long perTransaction = number(data, "per_transaction_limit");
        long daily = number(data, "daily_limit");
        long used = number(data, "daily_used");
        return new TopupLimits(perTransaction, Math.max(0, daily - used));
    }

    private JsonNode request(String path, Map<String, String> body, boolean notFoundAllowed) {
        return requestAt("/mock/banking/v1" + path, body, notFoundAllowed);
    }

    private JsonNode requestAt(String path, Map<String, String> body, boolean notFoundAllowed) {
        try {
            var builder =
                    HttpRequest.newBuilder(URI.create(baseUrl + path))
                            .timeout(timeout)
                            .header("X-Internal-Key", key)
                            .header("Accept", "application/json");
            if (body == null) builder.GET();
            else
                builder.header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json.write(body)));
            var response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 404 && notFoundAllowed) return null;
            if (response.statusCode() != 200)
                throw new Failure("Banking HTTP " + response.statusCode());
            JsonNode data = json.node(response.body()).get("data");
            if (data == null || data.isNull()) throw new Failure("Missing banking data");
            return data;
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
