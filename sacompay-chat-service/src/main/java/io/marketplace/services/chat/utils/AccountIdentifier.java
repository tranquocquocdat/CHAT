package io.marketplace.services.chat.utils;

/** Account identifiers remain strings to preserve leading zeros and supported prefixes. */
public final class AccountIdentifier {
    static final String PATTERN = "(?=.*[0-9])[A-Za-z0-9]{6,34}";

    public static boolean valid(String value) {
        return value != null && value.matches(PATTERN);
    }
}
