package vn.sacompay.chat.model;

import vn.sacompay.chat.support.TaskType;

public interface TaskDraft {
    String draftId();

    int version();

    String status();

    TaskType taskType();

    Long amount();

    SourceAccount sourceAccount();

    DraftProgress progress();

    TaskDraft copy();

    TaskDraft withVersion(int version);

    TaskDraft withStatus(String status);
}
