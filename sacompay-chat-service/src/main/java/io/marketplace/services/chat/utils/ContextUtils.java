package io.marketplace.services.chat.utils;

import io.marketplace.services.chat.common.context.RequestContext;
import io.marketplace.services.chat.common.exception.ApiException;
import io.marketplace.services.chat.common.exception.ErrorCode;

import org.springframework.context.i18n.LocaleContextHolder;

import java.util.Locale;

/** Accessors for the current synchronous HTTP request; never accepts identity from input data. */
public final class ContextUtils {
    private static final ThreadLocal<RequestContext> CONTEXT = new ThreadLocal<>();

    private ContextUtils() {}

    public static RequestContext current() {
        return CONTEXT.get();
    }

    public static void set(RequestContext context) {
        CONTEXT.set(context);
    }

    public static void clear() {
        CONTEXT.remove();
    }

    public static String customerId() {
        var context = current();
        if (context == null || context.customerId() == null)
            throw new ApiException(
                    401,
                    ErrorCode.AUTHENTICATION_REQUIRED,
                    "Authenticated customerId is required.",
                    false);
        return context.customerId();
    }

    public static String language() {
        return locale().getLanguage();
    }

    public static Locale locale() {
        var context = current();
        return context == null
                ? LocaleContextHolder.getLocale()
                : Locale.forLanguageTag(context.languageCode());
    }
}
