package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import vn.sacompay.chat.model.*;
import vn.sacompay.chat.support.TaskType;
import vn.sacompay.chat.transfer.TransferDraft;
import vn.sacompay.chat.transfer.TransferForm;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TransferDraftView(
        @JsonProperty("draft_id") String draftId,
        int version,
        String status,
        @JsonProperty("task_type") String taskType,
        @JsonProperty("source_account") SourceAccount sourceAccount,
        @JsonProperty("target_bank") Bank targetBank,
        @JsonProperty("target_account") String targetAccount,
        @JsonProperty("beneficiary_name") String beneficiaryName,
        Long amount,
        @JsonProperty("transfer_content") String transferContent,
        @JsonProperty("missing_fields") List<String> missingFields)
        implements DraftView {
    public static TransferDraftView from(TransferDraft value) {
        var form = TransferForm.from(value);
        return new TransferDraftView(
                value.draftId(),
                value.version(),
                value.status(),
                TaskType.TRANSFER.code(),
                form.sourceAccount(),
                form.targetBank(),
                form.targetAccount(),
                form.beneficiaryName(),
                form.amount(),
                form.transferContent(),
                value.progress().missingFields());
    }
}
