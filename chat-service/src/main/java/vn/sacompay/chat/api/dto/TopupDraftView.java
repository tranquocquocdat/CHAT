package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import vn.sacompay.chat.ai.AiContract;
import vn.sacompay.chat.model.SourceAccount;
import vn.sacompay.chat.topup.MobileTopupDraft;
import vn.sacompay.chat.topup.MobileTopupForm;

import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public record TopupDraftView(
        String draftId,
        int version,
        String status,
        String taskType,
        String phoneNumber,
        String providerCode,
        String providerName,
        Long amount,
        SourceAccount sourceAccount,
        long fee,
        Long totalAmount,
        List<String> missingFields)
        implements DraftView {
    public static TopupDraftView from(MobileTopupDraft value) {
        var form = MobileTopupForm.from(value);
        return new TopupDraftView(
                value.draftId(),
                value.version(),
                value.status(),
                AiContract.INTENT_TOPUP,
                form.phoneNumber(),
                form.providerCode(),
                form.providerName(),
                form.amount(),
                form.sourceAccount(),
                form.fee(),
                form.totalAmount(),
                value.progress().missingFields());
    }
}
