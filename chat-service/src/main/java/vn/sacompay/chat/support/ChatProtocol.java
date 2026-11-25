package vn.sacompay.chat.support;

/** Stable protocol values; changing them requires a contract change. */
public final class ChatProtocol {
    private ChatProtocol() {}

    public static final String LANGUAGE_VI = "vi";
    public static final String LANGUAGE_EN = "en";
    public static final String BLOCK_TEXT = "text";
    public static final String BLOCK_NOTICE = "notice";
    public static final String BLOCK_TRANSFER = "transfer_draft";
    public static final String BLOCK_TOPUP = "topup_draft";
    public static final String BLOCK_OPTIONS = "option_list";
    public static final String BLOCK_AMOUNTS = "amount_suggestions";
    public static final String STATE_MISSING = "missing";
    public static final String STATE_FILLED = "filled";
    public static final String STATE_VERIFIED = "verified";
    public static final String STATE_ERROR = "error";
    public static final String STATE_WARNING = "warning";
    public static final String LEVEL_WARNING = "warning";
    public static final String TEXT_PROPERTY = "text";
    public static final String IMAGE_PROPERTY = "image";
    public static final String LEVEL_INFO = "info";
    public static final String LEVEL_DANGER = "danger";
    public static final String JSON_UTF8 = "application/json;charset=UTF-8";
    public static final String OWNER_ATTRIBUTE = "owner";
    public static final String CHATS_PATH = "/sami/v1/chats";
    public static final String MESSAGES_PATH = "/{chat}/messages";
    public static final String CHAT_PATH = "/{chat}";
    public static final java.util.Set<String> LANGUAGES =
            java.util.Set.of(LANGUAGE_VI, LANGUAGE_EN);
    public static final int TEXT_LIMIT = 500;
    public static final int REFERENCE_LIMIT = 190;
    public static final int IMAGE_MAX_DIMENSION = 4096;
    public static final long IMAGE_MAX_PIXELS = 16_000_000L;
    public static final int DEFAULT_IMAGE_LIMIT = 2_097_152;
    public static final long DEFAULT_TURN_TIMEOUT_MS = 17_000L;
    public static final int DEFAULT_MAX_IMAGE_FAILURES = 3;
    public static final String HISTORY_PAGE_SIZE = "20";
}
