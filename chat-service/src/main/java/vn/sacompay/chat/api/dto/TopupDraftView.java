package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import vn.sacompay.chat.ai.AiContract;
import vn.sacompay.chat.model.SourceAccount;
import vn.sacompay.chat.topup.MobileTopupDraft;
import vn.sacompay.chat.topup.MobileTopupForm;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TopupDraftView(
        @JsonProperty("draft_id") String draftId,
        int version,
        String status,
        @JsonProperty("task_type") String taskType,
        @JsonProperty("phone_number") String phoneNumber,
        @JsonProperty("provider_code") String providerCode,
        @JsonProperty("provider_name") String providerName,
        Long amount,
        @JsonProperty("source_account") SourceAccount sourceAccount,
        long fee,
        @JsonProperty("total_amount") Long totalAmount,
        @JsonProperty("missing_fields") List<String> missingFields)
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
