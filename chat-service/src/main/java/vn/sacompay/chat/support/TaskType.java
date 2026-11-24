package vn.sacompay.chat.support;

import java.util.Map;

public enum TaskType {
    TRANSFER("transfer.domestic"),
    TOPUP("mobile.topup");
    private final String code;

    TaskType(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static TaskType fromDraft(Map<String, Object> draft) {
        String code =
                draft == null
                        ? TRANSFER.code
                        : String.valueOf(draft.getOrDefault("_task_type", TRANSFER.code));
        for (TaskType type : values()) if (type.code.equals(code)) return type;
        throw new IllegalArgumentException("Unknown draft task type");
    }
}
