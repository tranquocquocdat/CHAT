package io.marketplace.services.chat.common.security;

import java.security.Principal;

public record CurrentCustomer(String customerId) implements Principal {
    public CurrentCustomer {
        if (customerId == null
                || customerId.isBlank()
                || customerId.length() > 64
                || !customerId.equals(customerId.strip())) {
            throw new IllegalArgumentException("Invalid customerId claim");
        }
    }

    @Override
    public String getName() {
        return customerId;
    }
}
