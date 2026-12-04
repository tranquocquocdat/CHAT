package io.marketplace.services.chat.client.banking.response;

import io.marketplace.services.chat.model.banking.Beneficiary;
import io.marketplace.services.chat.model.banking.Recipient;

import tools.jackson.databind.JsonNode;

/** Wire contract of the standalone banking test server. */
public record BeneficiaryResponse(
        String displayName, String bankCode, String accountNo, String name) {
    public static BeneficiaryResponse read(JsonNode node) {
        return new BeneficiaryResponse(
                node.path("display_name").textValue(),
                node.path("bank_code").textValue(),
                node.path("account_no").textValue(),
                node.path("name").textValue());
    }

    public Beneficiary toBeneficiary() {
        return new Beneficiary(displayName, new Recipient(bankCode, accountNo, name));
    }
}
