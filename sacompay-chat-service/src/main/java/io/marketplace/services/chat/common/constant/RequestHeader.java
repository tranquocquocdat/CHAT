package io.marketplace.services.chat.common.constant;

public final class RequestHeader {
    private RequestHeader() {}

    public static final String SIGNATURE = "Signature";
    public static final String REQUEST_TIME = "X-RequestTime";
    public static final String DEVICE_ID = "X-DeviceId";
    public static final String TRACE_ID = "X-TraceId";
    public static final String NONCE = "X-Nonce";
    public static final String APP_VERSION = "X-AppVersion";
    public static final String PLATFORM = "X-Device-Platform";
    public static final String LANGUAGE = "X-LanguageCode";
    public static final String CUSTOMER_ID = "X-User-ID";
    public static final String FORWARDED_FOR = "X-Forwarded-For";
    public static final String USER_AGENT = "User-Agent";
}
