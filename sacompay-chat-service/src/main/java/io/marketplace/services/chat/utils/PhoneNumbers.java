package io.marketplace.services.chat.utils;

import java.util.regex.Pattern;

/** Normalizes phone input; provider lookup belongs to the business service. */
public final class PhoneNumbers {
    private static final Pattern FORMATTING = Pattern.compile("[\\s\\p{Zs}().-]");
    private static final Pattern COUNTRY_PREFIX = Pattern.compile("^(?:\\+84|0084|84)");
    private static final Pattern MOBILE = Pattern.compile("0[35789][0-9]{8}");

    private PhoneNumbers() {}

    public static String normalize(String value) {
        if (value == null) return null;
        String phone = FORMATTING.matcher(value.strip()).replaceAll("");
        phone = COUNTRY_PREFIX.matcher(phone).replaceFirst("0");
        return MOBILE.matcher(phone).matches() ? phone : null;
    }
}
