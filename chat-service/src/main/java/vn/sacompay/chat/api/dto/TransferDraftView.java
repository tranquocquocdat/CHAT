package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import vn.sacompay.chat.model.*;
import vn.sacompay.chat.support.TaskType;
import vn.sacompay.chat.transfer.TransferDraft;
import vn.sacompay.chat.transfer.TransferForm;

import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public record TransferDraftView(
        String draftId,
        int version,
        String status,
        String taskType,
        SourceAccount sourceAccount,
        Bank targetBank,
        String targetAccount,
        String beneficiaryName,
        Long amount,
        String transferContent,
        List<String> missingFields)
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
