package io.marketplace.services.chat.service.client.banking;

import io.marketplace.services.chat.common.constant.IntegrationContract;
import io.marketplace.services.chat.model.FundingAccountOption;
import io.marketplace.services.chat.utils.Json;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** BankInfo adapter using the existing mock contract until the real contract is supplied. */
@Component
@Profile({"local", "demo"})
public class BankInfoClient {
    private final BankingHttp http;

    public BankInfoClient(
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
        var result = new ArrayList<FundingAccountOption>();
        for (var node : http.list(IntegrationContract.ACCOUNTS_QUERY, customerId)) {
            var item = AccountResponse.read(node);
            result.add(item.toAccount());
        }
        return List.copyOf(result);
    }

    private record AccountResponse(String ref, String display, long availableBalance) {
        static AccountResponse read(JsonNode node) {
            var balance = node.path("available_balance");
            return new AccountResponse(
                    BankingHttp.text(node, "ref"),
                    BankingHttp.text(node, "display"),
                    balance.longValue());
        }

        FundingAccountOption toAccount() {
            return new FundingAccountOption(ref, display, availableBalance);
        }
    }
}
