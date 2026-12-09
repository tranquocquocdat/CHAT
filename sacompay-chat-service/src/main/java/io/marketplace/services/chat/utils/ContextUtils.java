package io.marketplace.services.chat.utils;

import io.marketplace.services.chat.common.constant.ChatProtocol;
import io.marketplace.services.chat.common.context.RequestContext;

import org.springframework.context.i18n.LocaleContextHolder;

import java.util.Locale;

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
        RequestContext context = current();
        return context == null || context.customerId() == null
                ? ChatProtocol.MOCK_CUSTOMER_ID
                : context.customerId();
    }

    public static String userName() {
        RequestContext context = current();
        return context == null ? ChatProtocol.MOCK_USER_NAME : context.userName();
    }

    public static String language() {
        return locale().getLanguage();
    }

    public static Locale locale() {
        RequestContext context = current();
        return context == null || context.languageCode() == null
                ? LocaleContextHolder.getLocale()
                : Locale.forLanguageTag(context.languageCode());
    }
}
