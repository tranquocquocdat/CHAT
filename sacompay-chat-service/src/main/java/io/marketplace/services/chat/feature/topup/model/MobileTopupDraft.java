package io.marketplace.services.chat.feature.topup.model;

import com.fasterxml.jackson.annotation.*;

import io.marketplace.services.chat.common.constant.DraftField;
import io.marketplace.services.chat.common.constant.DraftStatus;
import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.model.DraftProgress;
import io.marketplace.services.chat.model.FundingAccount;
import io.marketplace.services.chat.model.TaskDraft;

import lombok.*;
import lombok.experimental.Accessors;

import java.util.List;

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
    @Builder.Default private String status = DraftStatus.PENDING_INPUT.name();

    @JsonProperty(DraftField.PHONE_NUMBER)
    private String phoneNumber;

    private Long amount;

    @JsonProperty(DraftField.SOURCE_ACCOUNT)
    private FundingAccount sourceAccount;

    @JsonProperty(DraftField.PROVIDER_CODE)
    private String providerCode;

    @JsonProperty("provider_name")
    private String providerName;

    private long fee;

    @JsonProperty("total_amount")
    private Long totalAmount;

    @Builder.Default private List<Long> amountOptions = List.of();
    private Long defaultAmount;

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
