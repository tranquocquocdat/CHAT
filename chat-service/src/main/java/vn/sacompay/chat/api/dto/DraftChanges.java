package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record DraftChanges(
        String bankCode,
        String accountNo,
        Long amount,
        String reference,
        String sourceAccountRef,
        String phoneNumber) {
    public boolean isEmpty() {
        return bankCode == null
                && accountNo == null
                && amount == null
                && reference == null
                && sourceAccountRef == null
                && phoneNumber == null;
    }
}
