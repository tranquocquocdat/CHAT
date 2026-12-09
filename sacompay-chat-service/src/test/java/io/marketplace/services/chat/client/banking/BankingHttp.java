package io.marketplace.services.chat.client.banking;

import io.marketplace.services.chat.common.constant.IntegrationContract;
import io.marketplace.services.chat.common.constant.MockBankingContract;
import io.marketplace.services.chat.common.exception.BankingFailure;
import io.marketplace.services.chat.utils.Json;

import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/** Transport for mock-backed BankInfo/Bene adapters; no cross-service credential sharing. */
final class BankingHttp {
    private final Json json;
    private final String baseUrl;
    private final String key;
    private final Duration timeout;
    private final HttpClient http;

    BankingHttp(Json json, String baseUrl, String key, long timeoutMs) {
        this.json = json;
        this.baseUrl = baseUrl.strip().replaceAll("/+$", "");
        this.key = key;
        this.timeout = Duration.ofMillis(timeoutMs);
        this.http = HttpClient.newBuilder().connectTimeout(timeout).build();
    }

    boolean enabled() {
        return !baseUrl.isBlank();
    }

    JsonNode list(String query, String customerId) {
        if (!enabled()) {
            throw new BankingFailure("Banking endpoint is not configured");
        }
        if (customerId == null || customerId.isBlank()) {
            throw new BankingFailure("Missing banking customerId");
        }
        try {
            HttpRequest request =
                    HttpRequest.newBuilder(
                                    URI.create(
                                            baseUrl
                                                    + MockBankingContract.BANKING_PREFIX
                                                    + query
                                                    + URLEncoder.encode(
                                                            customerId, StandardCharsets.UTF_8)))
                            .timeout(timeout)
                            .header(IntegrationContract.INTERNAL_KEY_HEADER, key)
                            .header("Accept", "application/json")
                            .GET()
                            .build();
            HttpResponse<String> response =
                    http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new BankingFailure("Banking HTTP " + response.statusCode());
            }
            JsonNode data = json.node(response.body()).path("data");
            if (!data.isArray()) {
                throw new BankingFailure("Invalid banking list");
            }
            return data;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BankingFailure("Banking request interrupted");
        } catch (BankingFailure e) {
            throw e;
        } catch (Exception e) {
            throw new BankingFailure("Banking request failed");
        }
    }
}
