package io.marketplace.services.chat.client.banking.response;

import lombok.Builder;

import java.util.List;

@Builder
public record TopupCatalog(List<Long> amounts, Long defaultAmount, long fee) {
    public TopupCatalog {
        amounts = List.copyOf(amounts);
    }
}
