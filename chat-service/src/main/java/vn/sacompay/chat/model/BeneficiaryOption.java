package vn.sacompay.chat.model;

/** Saved display data, not an official name-inquiry result. */
public record BeneficiaryOption(
        String displayName, String bankCode, String bankName, String accountNo) {}
