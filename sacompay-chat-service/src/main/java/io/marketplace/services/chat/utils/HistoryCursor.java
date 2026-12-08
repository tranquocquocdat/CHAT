package io.marketplace.services.chat.utils;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

public final class HistoryCursor {
    private static final String VERSION = "v2";
    private static final String SEPARATOR = ":";

    private HistoryCursor() {}

    public record Position(long createdAt, String messageId) {}

    public static Position decode(String cursor, String chatId) {
        String decoded = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
        String[] parts = decoded.split(SEPARATOR, -1);
        if (parts.length != 4 || !VERSION.equals(parts[0]) || !parts[1].equals(chatId)) {
            throw new IllegalArgumentException("Invalid history cursor");
        }
        long createdAt = Long.parseLong(parts[2]);
        if (createdAt < 0) {
            throw new IllegalArgumentException("Invalid history cursor timestamp");
        }
        return new Position(createdAt, parts[3]);
    }

    public static String encode(String chatId, long createdAt, String messageId) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(
                        (VERSION + SEPARATOR + chatId + SEPARATOR + createdAt + SEPARATOR
                                        + messageId)
                                .getBytes(StandardCharsets.UTF_8));
    }
}
