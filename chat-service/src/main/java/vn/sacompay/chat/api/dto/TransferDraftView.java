package vn.sacompay.chat.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import vn.sacompay.chat.model.*;
import vn.sacompay.chat.transfer.TransferDraft;

import java.util.List;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public record TransferDraftView(
        String draftId,
        int version,
        String status,
        SourceAccount sourceAccount,
        Bank targetBank,
        String targetAccount,
        String beneficiaryName,
        Long amount,
        String transferContent,
        List<String> missingFields)
        implements DraftView {
    public static TransferDraftView from(TransferDraft value) {
        return new TransferDraftView(
                value.draftId(),
                value.version(),
                value.status(),
                value.sourceAccount(),
                value.bank(),
                value.account(),
                value.beneficiaryName(),
                value.amount(),
                value.reference(),
                value.progress().missingFields());
    }

    public TransferDraftView withVersion(int version) {
        return new TransferDraftView(
                draftId,
                version,
                status,
                sourceAccount,
                targetBank,
                targetAccount,
                beneficiaryName,
                amount,
                transferContent,
                missingFields);
    }
}
