package io.marketplace.services.chat.feature.topup.model;

public record TopupLimits(long perTransaction, long remainingDaily) {
    public TopupLimits {
        if (perTransaction < 0 || remainingDaily < 0)
            throw new IllegalArgumentException("Invalid topup limits");
    }
}
