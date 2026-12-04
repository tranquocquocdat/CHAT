package io.marketplace.services.chat.model;

import lombok.Builder;

/** Saved display data, not an official name-inquiry result. */
@Builder
public record BeneficiaryChoice(
        String displayName, String bankCode, String bankName, String accountNo) {}
