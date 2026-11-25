package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import vn.sacompay.chat.ai.AiContract;
import vn.sacompay.chat.model.SourceAccount;
import vn.sacompay.chat.topup.MobileTopupDraft;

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
        return new TopupDraftView(
                value.draftId(),
                value.version(),
                value.status(),
                AiContract.INTENT_TOPUP,
                value.phoneNumber(),
                value.providerCode(),
                value.providerName(),
                value.amount(),
                value.sourceAccount(),
                value.fee(),
                value.totalAmount(),
                value.progress().missingFields());
    }

    public TopupDraftView withVersion(int version) {
        return new TopupDraftView(
                draftId,
                version,
                status,
                taskType,
                phoneNumber,
                providerCode,
                providerName,
                amount,
                sourceAccount,
                fee,
                totalAmount,
                missingFields);
    }
}
