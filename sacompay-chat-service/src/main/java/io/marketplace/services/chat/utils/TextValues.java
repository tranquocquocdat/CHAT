package io.marketplace.services.chat.utils;

import java.text.Normalizer;
import java.util.Locale;

public final class TextValues {
    private TextValues() {}

    public static String normalize(String value) {
        return Normalizer.normalize(value.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replace('đ', 'd')
                .strip();
    }
}
