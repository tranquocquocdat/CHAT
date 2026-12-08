package io.marketplace.services.chat.feature.topup;

import com.fasterxml.jackson.annotation.*;

import io.marketplace.services.chat.client.banking.response.FundingAccount;
import io.marketplace.services.chat.common.constant.DraftField;
import io.marketplace.services.chat.common.constant.DraftStatus;
import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.feature.shared.DraftProgress;
import io.marketplace.services.chat.feature.shared.TaskDraft;

import lombok.*;
import lombok.experimental.Accessors;

import java.util.ArrayList;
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
public final class TopupDraftState implements TaskDraft {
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

    @Override
    public TaskType taskType() {
        return TaskType.TOPUP;
    }

    @Override
    public TopupDraftState copy() {
        return toBuilder()
                .progress(progress == null ? new DraftProgress() : progress.copy())
                .build();
    }

    @Override
    public TopupDraftState withVersion(int value) {
        return copy().version(value);
    }

    @Override
    public TopupDraftState withStatus(String value) {
        return copy().status(value);
    }

    public List<String> missingFields() {
        List<String> missing = new ArrayList<>();
        if (phoneNumber == null) {
            missing.add(DraftField.PHONE_NUMBER);
        } else if (providerCode == null) {
            missing.add(DraftField.PROVIDER_CODE);
        }
        if (amount == null) {
            missing.add(DraftField.AMOUNT);
        }
        if (sourceAccount == null) {
            missing.add(DraftField.SOURCE_ACCOUNT);
        }
        return List.copyOf(missing);
    }
}
