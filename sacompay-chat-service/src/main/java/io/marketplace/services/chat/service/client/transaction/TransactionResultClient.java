package io.marketplace.services.chat.service.client.transaction;

import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.model.transaction.VerifiedTransactionResult;

/** Trusted execution-service port. Implement against the bank's verified lookup contract. */
public interface TransactionResultClient {
    VerifiedTransactionResult lookup(TaskType taskType, String transactionId);
}
