package io.marketplace.services.chat.common.context;

import java.util.Locale;
import lombok.RequiredArgsConstructor;

/**
 * Thread-local context holder for user/session information. Stores language, customer info, and
 * other context that applies to the current request.
 */
@RequiredArgsConstructor
public class UserContext {
    private static final ThreadLocal<UserContext> CONTEXT = new ThreadLocal<>();

    private final String customerId;
    private final Locale locale;
    private final String timezone;

    /** Get the current user context. */
    public static UserContext getCurrent() {
        return CONTEXT.get();
    }

    /** Set the current user context. */
    public static void setCurrent(UserContext context) {
        CONTEXT.set(context);
    }

    /** Clear the current user context. */
    public static void clear() {
        CONTEXT.remove();
    }

    public String getCustomerId() {
        return customerId;
    }

    public Locale getLocale() {
        return locale;
    }

    public String getTimezone() {
        return timezone;
    }

    public String getLanguage() {
        return locale.getLanguage();
    }

    @Override
    public String toString() {
        return "UserContext{"
                + "customerId='"
                + customerId
                + '\''
                + ", locale="
                + locale
                + ", timezone='"
                + timezone
                + '\''
                + '}';
    }
}
