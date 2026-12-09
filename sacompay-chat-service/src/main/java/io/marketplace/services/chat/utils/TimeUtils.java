package io.marketplace.services.chat.utils;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

public final class TimeUtils {
    private TimeUtils() {}

    public static long nowMillis() {
        return System.currentTimeMillis();
    }

    public static long toEpochMillis(String isoTimestamp) {
        return Instant.parse(isoTimestamp).toEpochMilli();
    }

    public static String toIsoUtc(long epochMillis) {
        return Instant.ofEpochMilli(epochMillis).toString();
    }

    public static OffsetDateTime toUtcOffsetDateTime(String isoTimestamp) {
        return OffsetDateTime.parse(isoTimestamp).withOffsetSameInstant(ZoneOffset.UTC);
    }

    public static long nextTimestampMillis(long nowMillis, Long previousMillis) {
        return previousMillis == null
                ? nowMillis
                : Math.max(nowMillis, Math.addExact(previousMillis, 1));
    }
}
