package vn.sacompay.chat.banking;

import tools.jackson.databind.JsonNode;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import vn.sacompay.chat.support.AccountIdentifier;
import vn.sacompay.chat.support.IntegrationContract;
import vn.sacompay.chat.support.Json;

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
            if (!bank.matches("[0-9]{6}") || !AccountIdentifier.valid(account))
                throw new BankingFailure("Invalid beneficiary account");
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
