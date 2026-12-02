package io.marketplace.services.chat.common.constant;

import java.util.List;

/** Explicitly fake defaults used by demo adapters and amount suggestions. */
public final class DemoDefaults {
    private DemoDefaults() {}

    public static final List<Long> TRANSFER_AMOUNTS = List.of(100000L, 200000L, 500000L);
    public static final List<Long> TOPUP_AMOUNTS =
            List.of(30000L, 50000L, 100000L, 200000L, 500000L);
    public static final long TOPUP_DEFAULT_AMOUNT = 100000L;
}
