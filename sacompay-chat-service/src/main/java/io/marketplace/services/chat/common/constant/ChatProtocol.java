package io.marketplace.services.chat.common.constant;

import java.util.Set;

public final class ChatProtocol {
    private ChatProtocol() {}

    public static final String MOCK_CUSTOMER_ID = "demo-alice";
    public static final String MOCK_USER_NAME = "0901234567";

    public static final String OPERATION_MESSAGE = "MESSAGE";
    public static final String OPERATION_EDIT_DRAFT = "EDIT_DRAFT";
    public static final String OPERATION_UPDATE_RESULT = "UPDATE_RESULT";
    public static final int TRANSACTION_ID_LIMIT = 128;

    public static final String LANGUAGE_VI = "vi";
    public static final String LANGUAGE_EN = "en";
    public static final String STATE_MISSING = "missing";
    public static final String STATE_FILLED = "filled";
    public static final String TEXT_PROPERTY = "text";
    public static final String IMAGE_PROPERTY = "image";
    public static final String JSON_UTF8 = "application/json;charset=UTF-8";
    public static final String CHATS_PATH = "/sami/v1/chats";
    public static final String MESSAGES_PATH = "/{chat}/messages";
    public static final String CHAT_PATH = "/{chat}";
    public static final Set<String> LANGUAGES = Set.of(LANGUAGE_VI, LANGUAGE_EN);
    public static final int TEXT_LIMIT = 500;
    public static final int REFERENCE_LIMIT = 190;
    public static final int IMAGE_MAX_DIMENSION = 4096;
    public static final long IMAGE_MAX_PIXELS = 16_000_000L;
    public static final int DEFAULT_IMAGE_LIMIT = 2_097_152;
    public static final long DEFAULT_TURN_TIMEOUT_MS = 17_000L;
    public static final long DEFAULT_IMAGE_STORAGE_TIMEOUT_MS = 5_000L;
    public static final String HISTORY_PAGE_SIZE = "20";
}
