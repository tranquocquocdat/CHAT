package io.marketplace.services.chat.service.client.banking;

import io.marketplace.services.chat.common.constant.IntegrationContract;
import io.marketplace.services.chat.model.banking.Beneficiary;
import io.marketplace.services.chat.model.banking.Recipient;
import io.marketplace.services.chat.utils.Json;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** Bene adapter: saved recipients only, never a substitute for official name inquiry. */
@Component
@Profile({"local", "demo"})
public class BeneClient {
    private final BankingHttp http;

    public BeneClient(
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
        var result = new ArrayList<Beneficiary>();
        for (var node : http.list(IntegrationContract.BENEFICIARIES_QUERY, customerId))
            result.add(BeneficiaryResponse.read(node).toBeneficiary());
        return List.copyOf(result);
    }

    private record BeneficiaryResponse(
            String displayName, String bankCode, String accountNo, String name) {
        static BeneficiaryResponse read(JsonNode node) {
            var bank = BankingHttp.text(node, "bank_code");
            var account = BankingHttp.text(node, "account_no");
            return new BeneficiaryResponse(
                    BankingHttp.text(node, "display_name"),
                    bank,
                    account,
                    BankingHttp.text(node, "name"));
        }

        Beneficiary toBeneficiary() {
            return new Beneficiary(displayName, new Recipient(bankCode, accountNo, name));
        }
    }
}
