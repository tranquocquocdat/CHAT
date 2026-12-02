package io.marketplace.services.chat.common.context;

import jakarta.servlet.http.HttpServletRequest;

/** Transport metadata only; never persisted as a chat payload or forwarded to AI. */
public record RequestContext(
        String requestTime,
        String deviceId,
        String traceId,
        String nonce,
        String appVersion,
        String devicePlatform,
        String languageCode,
        String customerId,
        String forwardedFor,
        String userAgent,
        boolean signaturePresent) {
    public static final String ATTRIBUTE = RequestContext.class.getName();

    public static RequestContext from(HttpServletRequest request) {
        if (request.getAttribute(ATTRIBUTE) instanceof RequestContext context) return context;
        throw new IllegalStateException("Request headers were not resolved");
    }
}
