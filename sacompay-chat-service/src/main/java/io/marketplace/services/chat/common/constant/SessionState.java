package io.marketplace.services.chat.common.constant;

public enum SessionState {
    ACTIVE,
    CLOSED;

    public static boolean isActive(String state) {
        return ACTIVE.name().equals(state);
    }
}
