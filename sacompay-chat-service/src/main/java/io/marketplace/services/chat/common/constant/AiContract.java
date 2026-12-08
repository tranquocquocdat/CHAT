package io.marketplace.services.chat.common.constant;

public final class AiContract {
    private AiContract() {}

    public static final String INTENT_TRANSFER = "transfer.domestic";
    public static final String INTENT_TOPUP = "mobile.topup";
    public static final String INTENT_UNKNOWN = "unknown";
    public static final String PROVIDER_AZURE = "azure";
    public static final String PHASE_CONFIRMATION = "NEED_CONFIRMATION";
    public static final String PHASE_INFORMATION = "NEED_INFORMATION";
    public static final String IMAGE_NOT_DOCUMENT = "NOT_A_DOCUMENT";
    public static final String UNDERSTAND_PATH = "/internal/ai/v1/understand";
    public static final String SOURCE_TEXT = "text";
    public static final String SOURCE_IMAGE = "image";
    public static final String ROLE_USER = "user";
    public static final String ROLE_ASSISTANT = "assistant";
    public static final String SOURCE_CONTEXT = "context";
    public static final int HISTORY_USER_TURNS = 2;
    public static final int HISTORY_SCAN_LIMIT = 20;
    public static final String REDACTED_RECIPIENT = "[recipient]";
    public static final String HISTORY_DRAFT_SUMMARY =
            "task=%s; version=%s; status=%s; amount=%s; missing=%s";
    public static final String ROLE_SYSTEM = "system";
    public static final String QR_DECODED = "qr_decoded";
    public static final int SCHEMA_VERSION = 1;
    public static final String BANK_RESOLVED = "resolved";
    public static final String BANK_NO_MATCH = "no_match";
    public static final String NAPAS_BANK_CODE_PATTERN = "[0-9]{6}";
    public static final int CONNECT_TIMEOUT_SECONDS = 3;
}
