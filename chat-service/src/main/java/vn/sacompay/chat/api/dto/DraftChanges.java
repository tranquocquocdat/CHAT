package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record DraftChanges(
        @JsonProperty("bank_code") String bankCode,
        @JsonProperty("account_no") String accountNo,
        Long amount,
        String reference,
        @JsonProperty("source_account_ref") String sourceAccountRef,
        @JsonProperty("phone_number") String phoneNumber) {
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
