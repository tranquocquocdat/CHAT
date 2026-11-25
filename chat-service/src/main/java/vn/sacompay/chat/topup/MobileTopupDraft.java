package vn.sacompay.chat.topup;

import com.fasterxml.jackson.annotation.*;

import lombok.*;
import lombok.experimental.Accessors;

import vn.sacompay.chat.model.*;
import vn.sacompay.chat.support.TaskType;

/** Verified topup inputs; eligibility and presentation are recalculated each turn. */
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
public final class MobileTopupDraft implements TaskDraft {
    @JsonProperty("draft_id")
    private String draftId;

    @Builder.Default private int version = 1;
    @Builder.Default private String status = "PENDING_INPUT";

    @JsonProperty("phone_number")
    private String phoneNumber;

    private Long amount;

    @JsonProperty("source_account")
    private SourceAccount sourceAccount;

    @JsonProperty("provider_code")
    private String providerCode;

    @JsonProperty("provider_name")
    private String providerName;

    private long fee;

    @JsonProperty("total_amount")
    private Long totalAmount;

    @JsonUnwrapped @Builder.Default private DraftProgress progress = new DraftProgress();

    @JsonProperty("_task_type")
    @Override
    public TaskType taskType() {
        return TaskType.TOPUP;
    }

    @Override
    public MobileTopupDraft copy() {
        return toBuilder()
                .progress(progress == null ? new DraftProgress() : progress.copy())
                .build();
    }

    @Override
    public MobileTopupDraft withVersion(int value) {
        return copy().version(value);
    }

    @Override
    public MobileTopupDraft withStatus(String value) {
        return copy().status(value);
    }
}
