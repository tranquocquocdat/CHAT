package io.marketplace.services.chat.utils;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.regex.*;

public final class AmountParser {
    private static final Pattern AMOUNT =
            Pattern.compile(
                    "^([0-9]+(?:[.,][0-9]+)*)(?:\\s*)(k|nghin|ngan|tr|trieu|cu|vnd|d|dong)?$");

    public static OptionalLong parse(String input) {
        if (input == null) return OptionalLong.empty();
        String normalized =
                Normalizer.normalize(input.strip().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                        .replaceAll("\\p{M}", "")
                        .replace('đ', 'd');
        Matcher shorthand = Pattern.compile("^([0-9]+)\\s*(tr|k)([0-9]{1,6})$").matcher(normalized);
        if (shorthand.matches()) {
            int scale = shorthand.group(2).equals("tr") ? 6 : 3;
            if (shorthand.group(3).length() > scale) return OptionalLong.empty();
            try {
                return checked(
                        new BigDecimal(shorthand.group(1) + "." + shorthand.group(3))
                                .movePointRight(scale)
                                .longValueExact());
            } catch (ArithmeticException | NumberFormatException e) {
                return OptionalLong.empty();
            }
        }
        Matcher m = AMOUNT.matcher(normalized);
        if (!m.matches()) return OptionalLong.empty();
        try {
            String raw = m.group(1), unit = m.group(2);
            long multiplier =
                    "k".equals(unit) || "nghin".equals(unit) || "ngan".equals(unit)
                            ? 1000
                            : "tr".equals(unit) || "trieu".equals(unit) || "cu".equals(unit)
                                    ? 1000000
                                    : 1;
            if (multiplier == 1) {
                if (raw.matches("[0-9]{1,3}([.,][0-9]{3})+"))
                    raw = raw.replace(".", "").replace(",", "");
                else if (raw.contains(".") || raw.contains(",")) return OptionalLong.empty();
            } else raw = raw.replace(',', '.');
            long value =
                    new BigDecimal(raw).multiply(BigDecimal.valueOf(multiplier)).longValueExact();
            return checked(value);
        } catch (ArithmeticException | NumberFormatException e) {
            return OptionalLong.empty();
        }
    }

    private static OptionalLong checked(long value) {
        return value > 0 && value <= 999999999999L ? OptionalLong.of(value) : OptionalLong.empty();
    }
}
