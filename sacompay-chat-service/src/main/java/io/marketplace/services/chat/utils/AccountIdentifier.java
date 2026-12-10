package io.marketplace.services.chat.utils;

import java.util.regex.Pattern;

public final class AccountIdentifier {
    static final String PATTERN = "(?=.*[0-9])[A-Za-z0-9]{6,34}";
    private static final Pattern SEPARATORS = Pattern.compile("[\\s-]");

    private AccountIdentifier() {}

    public static String normalize(String value) {
        return value == null ? null : SEPARATORS.matcher(value).replaceAll("");
    }

    public static boolean valid(String value) {
        return value != null && value.matches(PATTERN);
    }
}
