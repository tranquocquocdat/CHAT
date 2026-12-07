package io.marketplace.services.chat.feature.shared;

import io.marketplace.services.chat.client.banking.response.FundingAccount;
import io.marketplace.services.chat.common.constant.TaskType;

public interface TaskDraft {
    String draftId();

    int version();

    String status();

    TaskType taskType();

    Long amount();

    FundingAccount sourceAccount();

    DraftProgress progress();

    TaskDraft copy();

    TaskDraft withVersion(int version);

    TaskDraft withStatus(String status);
}
