package vn.sacompay.chat.api.dto;

import lombok.Builder;

/**
 * Transfer draft data.
 */
@Builder
public record DraftDto(
    String draftId,
    int version,
    String status,
    String beneficiaryName,
    String bankCode,
    String accountNumber,
    Long amount,
    String note
) {}
