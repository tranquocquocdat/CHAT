package io.marketplace.services.chat.client.banking.response;

public record FundingAccountOption(String ref, String display, long balance) {
    public FundingAccount summary() {
        return new FundingAccount(ref, display);
    }
}
