package io.marketplace.services.chat.client.banking;

import io.marketplace.services.chat.client.banking.response.AccountResponse;
import io.marketplace.services.chat.client.banking.response.FundingAccountOption;
import io.marketplace.services.chat.common.constant.MockBankingContract;
import io.marketplace.services.chat.utils.Json;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;

import java.util.*;
import java.util.ArrayList;

/** BankInfo adapter using the existing mock contract until the real contract is supplied. */
@Component
@Profile({"local", "demo", "debug"})
public class FixtureBankInfoClient {
    private final BankingHttp http;

    public FixtureBankInfoClient(
            Json json,
            @Value("${chat.bank-info.base-url:${BANKING_BASE_URL:}}") String url,
            @Value("${chat.bank-info.key:${BANKING_MOCK_KEY:demo-banking-key}}") String key,
            @Value("${chat.bank-info.timeout-ms:${BANKING_TIMEOUT_MS:2000}}") long timeoutMs) {
        http = new BankingHttp(json, url, key, timeoutMs);
    }

    public boolean enabled() {
        return http.enabled();
    }

    public List<FundingAccountOption> accounts(String customerId) {
        ArrayList<FundingAccountOption> result = new ArrayList<FundingAccountOption>();
        for (JsonNode node : http.list(MockBankingContract.ACCOUNTS_QUERY, customerId)) {
            AccountResponse item = AccountResponse.read(node);
            result.add(item.toAccount());
        }
        return List.copyOf(result);
    }
}
