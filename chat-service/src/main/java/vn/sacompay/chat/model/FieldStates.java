package vn.sacompay.chat.model;

import com.fasterxml.jackson.annotation.*;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.With;

import vn.sacompay.chat.support.DraftField;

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
            case DraftField.BANK -> withBank(value);
            case DraftField.ACCOUNT_NO -> withAccountNo(value);
            case DraftField.BENEFICIARY_NAME -> withBeneficiaryName(value);
            case DraftField.AMOUNT -> withAmount(value);
            case DraftField.SOURCE_ACCOUNT -> withSourceAccount(value);
            case DraftField.REFERENCE -> withReference(value);
            case DraftField.PHONE_NUMBER -> withPhoneNumber(value);
            default -> this;
        };
    }
}
