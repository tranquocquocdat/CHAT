package io.marketplace.services.chat.client.transaction.response;

import io.marketplace.services.chat.client.transaction.response.component.TransactionDetails;

import lombok.Builder;

@Builder
public record VerifiedTransactionResult(
        String customerId,
        String transactionId,
        TransactionDetails executed,
        String status,
        String completedAt) {}
