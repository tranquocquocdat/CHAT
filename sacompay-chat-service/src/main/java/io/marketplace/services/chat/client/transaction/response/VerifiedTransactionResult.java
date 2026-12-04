package io.marketplace.services.chat.client.transaction.response;

import io.marketplace.services.chat.client.transaction.response.component.TransactionDetails;

import lombok.Builder;

/** Supplied only by a trusted adapter, never deserialized from a Mobile request. */
@Builder
public record VerifiedTransactionResult(
        String customerId,
        String transactionId,
        TransactionDetails executed,
        String status,
        String completedAt) {}
