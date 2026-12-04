package io.marketplace.services.chat.common.security;

import java.security.Principal;

/** Identity established by the token filter, never by request JSON or identity headers. */
public record CurrentCustomer(String customerId) implements Principal {
    public CurrentCustomer {
        if (customerId == null
                || customerId.isBlank()
                || customerId.length() > 64
                || !customerId.equals(customerId.strip()))
            throw new IllegalArgumentException("Invalid customerId claim");
    }

    @Override
    public String getName() {
        return customerId;
    }
}
