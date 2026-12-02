package io.marketplace.services.chat.model.transaction;

/** Supplied only by a trusted adapter, never deserialized from a Mobile request. */
public record VerifiedTransactionResult(
        String customerId,
        String transactionId,
        TransactionDetails executed,
        String status,
        String completedAt,
        boolean simulated) {
    public VerifiedTransactionResult(
            String customerId,
            String transactionId,
            TransactionDetails executed,
            String status,
            String completedAt) {
        this(customerId, transactionId, executed, status, completedAt, false);
    }
}
