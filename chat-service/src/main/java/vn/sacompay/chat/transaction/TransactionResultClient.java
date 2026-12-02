package vn.sacompay.chat.transaction;

import vn.sacompay.chat.support.TaskType;

/** Trusted execution-service port. Implement against the bank's verified lookup contract. */
public interface TransactionResultClient {
    VerifiedTransactionResult lookup(TaskType taskType, String transactionId);
}
