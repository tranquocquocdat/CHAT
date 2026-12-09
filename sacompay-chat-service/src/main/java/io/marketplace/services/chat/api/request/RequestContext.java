package io.marketplace.services.chat.api.request;

import lombok.Builder;

@Builder(toBuilder = true)
public record RequestContext(
        String requestTime,
        String deviceId,
        String traceId,
        String nonce,
        String appVersion,
        String devicePlatform,
        String languageCode,
        String customerId,
        String userName,
        String forwardedFor,
        String userAgent,
        boolean signaturePresent) {
    public static final String ATTRIBUTE = RequestContext.class.getName();
}
