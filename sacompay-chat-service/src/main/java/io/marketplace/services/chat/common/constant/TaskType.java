package io.marketplace.services.chat.common.constant;

import com.fasterxml.jackson.annotation.JsonValue;

import io.marketplace.services.chat.feature.shared.TaskDraft;

public enum TaskType {
    TRANSFER(AiContract.INTENT_TRANSFER),
    TOPUP(AiContract.INTENT_TOPUP);
    private final String code;

    TaskType(String code) {
        this.code = code;
    }

    @JsonValue
    public String code() {
        return code;
    }

    public static TaskType fromDraft(TaskDraft draft) {
        return draft == null ? TRANSFER : draft.taskType();
    }
}
