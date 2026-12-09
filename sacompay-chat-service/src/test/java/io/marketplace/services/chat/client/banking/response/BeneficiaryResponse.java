package io.marketplace.services.chat.client.banking.response;

import tools.jackson.databind.JsonNode;

/** Wire contract of the standalone banking test server. */
public record BeneficiaryResponse(
        String displayName, String bankCode, String accountNo, String name) {
    public static BeneficiaryResponse read(JsonNode node) {
        return new BeneficiaryResponse(
                node.path("display_name").stringValue(),
                node.path("bank_code").stringValue(),
                node.path("account_no").stringValue(),
                node.path("name").stringValue());
    }

    public Beneficiary toBeneficiary() {
        return new Beneficiary(displayName, new Recipient(bankCode, accountNo, name));
    }
}
