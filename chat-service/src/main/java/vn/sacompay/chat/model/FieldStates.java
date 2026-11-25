package vn.sacompay.chat.model;

import com.fasterxml.jackson.annotation.*;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import lombok.With;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@With
public record FieldStates(
        String bank,
        String accountNo,
        String beneficiaryName,
        String amount,
        String sourceAccount,
        String reference,
        String phoneNumber) {
    public static FieldStates empty() {
        return new FieldStates(null, null, null, null, null, null, null);
    }

    public FieldStates with(String field, String value) {
        return switch (field) {
            case "bank" -> withBank(value);
            case "account_no" -> withAccountNo(value);
            case "beneficiary_name" -> withBeneficiaryName(value);
            case "amount" -> withAmount(value);
            case "source_account" -> withSourceAccount(value);
            case "reference" -> withReference(value);
            case "phone_number" -> withPhoneNumber(value);
            default -> this;
        };
    }
}
