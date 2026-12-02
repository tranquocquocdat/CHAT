package io.marketplace.services.chat.model;

/** Saved display data, not an official name-inquiry result. */
public record BeneficiaryChoice(
        String displayName, String bankCode, String bankName, String accountNo) {}
