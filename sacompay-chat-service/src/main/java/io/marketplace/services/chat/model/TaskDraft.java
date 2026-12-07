package io.marketplace.services.chat.model;

import io.marketplace.services.chat.common.constant.TaskType;
import io.marketplace.services.chat.model.banking.FundingAccount;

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
