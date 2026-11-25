package vn.sacompay.chat.support;

import com.fasterxml.jackson.annotation.JsonValue;

import vn.sacompay.chat.model.TaskDraft;

public enum TaskType {
    TRANSFER("transfer.domestic"),
    TOPUP("mobile.topup");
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
