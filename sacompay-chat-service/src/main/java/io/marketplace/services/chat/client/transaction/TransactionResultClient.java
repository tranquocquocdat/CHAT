package io.marketplace.services.chat.client.transaction;

import io.marketplace.services.chat.client.transaction.response.VerifiedTransactionResult;
import io.marketplace.services.chat.common.constant.TaskType;

public interface TransactionResultClient {
    VerifiedTransactionResult lookup(TaskType taskType, String transactionId);
}
