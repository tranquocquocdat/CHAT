package io.marketplace.services.chat.client.banking;

import io.marketplace.services.chat.client.banking.response.Beneficiary;
import io.marketplace.services.chat.client.banking.response.BeneficiaryResponse;
import io.marketplace.services.chat.common.constant.MockBankingContract;
import io.marketplace.services.chat.utils.Json;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;

import java.util.*;
import java.util.ArrayList;

/** Bene adapter: saved recipients only, never a substitute for official name inquiry. */
@Component
@Profile({"local", "demo", "debug"})
public class FixtureBeneClient {
    private final BankingHttp http;

    public FixtureBeneClient(
            Json json,
            @Value("${chat.bene.base-url:${BANKING_BASE_URL:}}") String url,
            @Value("${chat.bene.key:${BANKING_MOCK_KEY:demo-banking-key}}") String key,
            @Value("${chat.bene.timeout-ms:${BANKING_TIMEOUT_MS:2000}}") long timeoutMs) {
        http = new BankingHttp(json, url, key, timeoutMs);
    }

    public boolean enabled() {
        return http.enabled();
    }

    public List<Beneficiary> beneficiaries(String customerId) {
        ArrayList<Beneficiary> result = new ArrayList<Beneficiary>();
        for (JsonNode node : http.list(MockBankingContract.BENEFICIARIES_QUERY, customerId)) {
            result.add(BeneficiaryResponse.read(node).toBeneficiary());
        }
        return List.copyOf(result);
    }
}
