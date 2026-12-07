package io.marketplace.services.chat.feature.transfer;

import com.fasterxml.jackson.annotation.*;

import io.marketplace.services.chat.common.constant.DraftField;
import io.marketplace.services.chat.common.constant.DraftStatus;
import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.feature.transfer.support.BeneficiaryChoice;
import io.marketplace.services.chat.model.DraftProgress;
import io.marketplace.services.chat.model.TaskDraft;
import io.marketplace.services.chat.model.banking.BankInfo;
import io.marketplace.services.chat.model.banking.FundingAccount;

import lombok.*;
import lombok.experimental.Accessors;

import java.util.List;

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
public final class TransferDraftState implements TaskDraft {
    @JsonProperty("draft_id")
    private String draftId;

    @Builder.Default private int version = 1;
    @Builder.Default private String status = DraftStatus.PENDING_INPUT.name();

    @JsonProperty(DraftField.SOURCE_ACCOUNT)
    private FundingAccount sourceAccount;

    @JsonProperty("target_bank")
    private BankInfo bank;

    @JsonProperty("target_account")
    private String account;

    @JsonProperty(DraftField.BENEFICIARY_NAME)
    private String beneficiaryName;

    private Long amount;

    @JsonProperty("transfer_content")
    private String reference;

    @Builder.Default private List<BeneficiaryChoice> beneficiaryOptions = List.of();

    @JsonUnwrapped @Builder.Default private DraftProgress progress = new DraftProgress();

    @Override
    public TaskType taskType() {
        return TaskType.TRANSFER;
    }

    public String bankCode() {
        return bank == null ? null : bank.code();
    }

    @Override
    public TransferDraftState copy() {
        return toBuilder()
                .progress(progress == null ? new DraftProgress() : progress.copy())
                .build();
    }

    @Override
    public TransferDraftState withVersion(int value) {
        return copy().version(value);
    }

    @Override
    public TransferDraftState withStatus(String value) {
        return copy().status(value);
    }
}
