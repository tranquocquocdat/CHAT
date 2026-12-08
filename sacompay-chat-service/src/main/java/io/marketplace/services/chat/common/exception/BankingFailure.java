package io.marketplace.services.chat.common.exception;

public class BankingFailure extends RuntimeException {
    public BankingFailure(String message) {
        super(message);
    }
}
