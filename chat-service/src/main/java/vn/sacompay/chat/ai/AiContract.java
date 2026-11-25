package vn.sacompay.chat.ai;

/** Stable protocol values; changing them requires a contract change. */
public final class AiContract {
    private AiContract() {}

    public static final String INTENT_TRANSFER = "transfer.domestic";
    public static final String INTENT_TOPUP = "mobile.topup";
    public static final String INTENT_UNKNOWN = "unknown";
    public static final String PROVIDER_AZURE = "azure";
    public static final String PROVIDER_OLLAMA = "ollama";
    public static final String PROVIDER_CONTRACT = "contract";
    public static final String RELATION_NEW = "new";
    public static final String RELATION_CONTINUE = "continue";
    public static final String RELATION_OTHER = "other";
    public static final String CHANGE_FILL = "fill";
    public static final String CHANGE_CORRECTION = "correction";
    public static final String CHANGE_NEW_RECIPIENT = "new_recipient";
    public static final String CHANGE_CANCEL = "cancel";
    public static final String CHANGE_NONE = "none";
    public static final String PHASE_CONFIRMATION = "NEED_CONFIRMATION";
    public static final String PHASE_BENEFICIARY = "NEED_BENEFICIARY";
    public static final String PHASE_INFORMATION = "NEED_INFORMATION";
    public static final String IMAGE_OK = "OK";
    public static final String IMAGE_TIMEOUT = "TIMEOUT";
    public static final String IMAGE_ERROR = "ERROR";
    public static final String IMAGE_NOT_DOCUMENT = "NOT_A_DOCUMENT";
    public static final String QR_TRANSFER = "VIETQR_TRANSFER";
    public static final String QR_ACCOUNT = "account";
    public static final String UNDERSTAND_PATH = "/internal/ai/v1/understand";
    public static final String OLLAMA_CHAT_PATH = "/api/chat";
    public static final String DEFAULT_OLLAMA_MODEL = "qwen2.5:3b";
    public static final String OLLAMA_SCHEMA_RESOURCE = "/ai/ollama-understand.schema.json";
    public static final String OLLAMA_PROMPT_RESOURCE = "/ai/ollama-understand-prompt.txt";
    public static final String SOURCE_TEXT = "text";
    public static final String SOURCE_IMAGE = "image";
    public static final String ROLE_USER = "user";
    public static final String ROLE_SYSTEM = "system";
    public static final String OLLAMA_PROMPT_VERSION_PREFIX = "ollama.";
    public static final int SCHEMA_VERSION = 1;
    public static final int QR_VERSION = 1;
    public static final int CONNECT_TIMEOUT_SECONDS = 3;
    public static final int OLLAMA_TEMPERATURE = 0;
}
