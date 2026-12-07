package io.marketplace.services.chat.client.banking.response;

import io.marketplace.services.chat.model.banking.FundingAccountOption;

import tools.jackson.databind.JsonNode;

/** Wire contract of the standalone banking test server. */
public record AccountResponse(String ref, String display, long availableBalance) {
    public static AccountResponse read(JsonNode node) {
        return new AccountResponse(
                node.path("ref").textValue(),
                node.path("display").textValue(),
                node.path("available_balance").longValue());
    }

    public FundingAccountOption toAccount() {
        return new FundingAccountOption(ref, display, availableBalance);
    }
}
