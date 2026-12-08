package io.marketplace.services.chat.feature.transfer;

import com.fasterxml.jackson.annotation.*;

import io.marketplace.services.chat.client.banking.response.BankInfo;
import io.marketplace.services.chat.client.banking.response.FundingAccount;
import io.marketplace.services.chat.common.constant.DraftField;
import io.marketplace.services.chat.common.constant.DraftStatus;
import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.feature.shared.DraftProgress;
import io.marketplace.services.chat.feature.shared.TaskDraft;
import io.marketplace.services.chat.feature.transfer.support.BeneficiaryOptions;
import io.marketplace.services.chat.model.api.BeneficiaryOption;

import lombok.*;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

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

    @Builder.Default private List<BeneficiaryOption> beneficiaryOptions = List.of();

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
                .beneficiaryOptions(
                        beneficiaryOptions == null
                                ? null
                                : BeneficiaryOptions.copy(beneficiaryOptions))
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

    public boolean lookupFailed() {
        return bank != null && account != null && beneficiaryName == null;
    }

    public static boolean missingAllTransferDetails(List<String> missing) {
        return new HashSet<>(missing)
                .containsAll(List.of(DraftField.AMOUNT, DraftField.ACCOUNT_NO, DraftField.BANK));
    }

    public List<String> missingFields() {
        List<String> missing = new ArrayList<>();
        if (bank == null) {
            missing.add(DraftField.BANK);
        }
        if (account == null) {
            missing.add(DraftField.ACCOUNT_NO);
        }
        if (lookupFailed()) {
            missing.add(DraftField.BENEFICIARY_NAME);
        }
        if (amount == null || amount <= 0) {
            missing.add(DraftField.AMOUNT);
        }
        if (sourceAccount == null
                || sourceAccount.ref() == null
                || sourceAccount.display() == null) {
            missing.add(DraftField.SOURCE_ACCOUNT);
        }
        return List.copyOf(missing);
    }
}
