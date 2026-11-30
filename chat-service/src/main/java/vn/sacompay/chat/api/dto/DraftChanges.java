package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record DraftChanges(
        @JsonProperty("bankCode") String bankCode,
        @JsonProperty("accountNo") String accountNo,
        Long amount,
        String reference,
        @JsonProperty("sourceAccountRef") String sourceAccountRef,
        @JsonProperty("phoneNumber") String phoneNumber) {
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isEmpty() {
        return bankCode == null
                && accountNo == null
                && amount == null
                && reference == null
                && sourceAccountRef == null
                && phoneNumber == null;
    }
}
