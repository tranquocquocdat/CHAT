package io.marketplace.services.chat.common.exception;

/** Sanitized upstream failure; never include credentials or account payloads. */
public class BankingFailure extends RuntimeException {
    public BankingFailure(String message) {
        super(message);
    }
}
