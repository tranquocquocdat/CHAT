package io.marketplace.services.chat.client.banking.response;

public record TopupLimits(long perTransaction, long remainingDaily) {
    public TopupLimits {
        if (perTransaction < 0 || remainingDaily < 0)
            throw new IllegalArgumentException("Invalid topup limits");
    }
}
