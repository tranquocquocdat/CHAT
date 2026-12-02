package vn.sacompay.chat.transfer;

import com.fasterxml.jackson.annotation.*;
import lombok.*;
import lombok.experimental.Accessors;

import vn.sacompay.chat.model.*;
import vn.sacompay.chat.support.DraftField;
import vn.sacompay.chat.support.DraftStatus;

import vn.sacompay.chat.support.TaskType;

/** Verified transfer inputs and the workflow needed to continue the same draft. */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
@Accessors(fluent = true)
@JsonAutoDetect(
        fieldVisibility = JsonAutoDetect.Visibility.ANY,
        getterVisibility = JsonAutoDetect.Visibility.NONE,
        isGetterVisibility = JsonAutoDetect.Visibility.NONE)
@JsonIgnoreProperties(ignoreUnknown = true)
public final class TransferDraft implements TaskDraft {
    @JsonProperty("draft_id")
    private String draftId;

    @Builder.Default private int version = 1;
    @Builder.Default private String status = DraftStatus.PENDING_INPUT.name();

    @JsonProperty(DraftField.SOURCE_ACCOUNT)
    private SourceAccount sourceAccount;

    @JsonProperty("target_bank")
    private Bank bank;

    @JsonProperty("target_account")
    private String account;

    @JsonProperty(DraftField.BENEFICIARY_NAME)
    private String beneficiaryName;

    private Long amount;

    @JsonProperty("transfer_content")
    private String reference;

    @Builder.Default
    private java.util.List<BeneficiaryOption> beneficiaryOptions = java.util.List.of();

    @JsonUnwrapped @Builder.Default private DraftProgress progress = new DraftProgress();

    @Override
    public TaskType taskType() {
        return TaskType.TRANSFER;
    }

    public String bankCode() {
        return bank == null ? null : bank.code();
    }

    @Override
    public TransferDraft copy() {
        return toBuilder()
                .progress(progress == null ? new DraftProgress() : progress.copy())
                .build();
    }

    @Override
    public TransferDraft withVersion(int value) {
        return copy().version(value);
    }

    @Override
    public TransferDraft withStatus(String value) {
        return copy().status(value);
    }
}
