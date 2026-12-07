package io.marketplace.services.chat.model.banking;

public record FundingAccountOption(String ref, String display, long balance) {
    public FundingAccount summary() {
        return new FundingAccount(ref, display);
    }
}
