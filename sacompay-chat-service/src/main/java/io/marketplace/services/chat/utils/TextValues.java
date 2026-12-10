package io.marketplace.services.chat.utils;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

public final class TextValues {
    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}");
    private static final Pattern UNSUPPORTED_TRANSFER_CHARACTERS =
            Pattern.compile("[^A-Za-z0-9 .,/_-]");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private TextValues() {}

    public static String withoutAccents(String value) {
        return DIACRITICS
                .matcher(Normalizer.normalize(value, Normalizer.Form.NFD))
                .replaceAll("")
                .replace('đ', 'd')
                .replace('Đ', 'D');
    }

    public static String normalizeTransferContent(String value) {
        String content = withoutAccents(Objects.toString(value, ""));
        content = UNSUPPORTED_TRANSFER_CHARACTERS.matcher(content).replaceAll(" ");
        return WHITESPACE.matcher(content).replaceAll(" ").strip();
    }

    public static String normalizeAliasInput(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }

    public static String normalize(String value) {
        return withoutAccents(value.toLowerCase(Locale.ROOT)).strip();
    }
}
