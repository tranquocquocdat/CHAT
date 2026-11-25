package vn.sacompay.chat.transfer;

import com.fasterxml.jackson.annotation.*;
import lombok.*;
import lombok.experimental.Accessors;

import vn.sacompay.chat.model.*;
import vn.sacompay.chat.support.DraftField;
import vn.sacompay.chat.support.DraftStatus;
import vn.sacompay.chat.support.Json;
import vn.sacompay.chat.support.TaskType;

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

    @JsonProperty("_origin")
    private String origin;

    @JsonProperty("_recipient_in_contacts")
    private Boolean recipientInContacts;

    @JsonProperty("_amount_conflict")
    private boolean amountConflict;

    @JsonProperty("_ask_reference")
    private boolean askReference;

    @JsonProperty("_clarify_correction")
    private boolean clarifyCorrection;

    @JsonProperty("_candidate_choices")
    @Builder.Default
    private CandidateChoices candidateChoices = CandidateChoices.empty();

    @JsonProperty("_options")
    @Builder.Default
    private List<DraftOption> options = List.of();

    @JsonProperty("_option_field")
    private String optionField;

    @JsonUnwrapped @Builder.Default private DraftProgress progress = new DraftProgress();

    static TransferDraft create() {
        return builder()
                .draftId(Json.id())
                .sourceAccount(new SourceAccount("source-demo", "SacomPay •• 6789"))
                .build();
    }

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
                .options(options == null ? List.of() : List.copyOf(options))
                .candidateChoices(
                        candidateChoices == null ? CandidateChoices.empty() : candidateChoices)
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

    public void clearOptions() {
        options = List.of();
        optionField = null;
    }
}
