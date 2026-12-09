package io.marketplace.services.chat.utils;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

class TimeUtilsTest {
    @Test
    void timestampRoundTripPreservesMillisecondsAndUtcFormat() {
        long timestamp = 1796806800123L;
        String isoTimestamp = TimeUtils.toIsoUtc(timestamp);
        assertThat(isoTimestamp).endsWith("Z");
        assertThat(TimeUtils.toEpochMillis(isoTimestamp)).isEqualTo(timestamp);
    }

    @Test
    void nextTimestampMaintainsMessageOrderWhenClockStallsOrMovesBack() {
        assertThat(TimeUtils.nextTimestampMillis(1000L, null)).isEqualTo(1000L);
        assertThat(TimeUtils.nextTimestampMillis(1000L, 999L)).isEqualTo(1000L);
        assertThat(TimeUtils.nextTimestampMillis(1000L, 1000L)).isEqualTo(1001L);
        assertThat(TimeUtils.nextTimestampMillis(900L, 1000L)).isEqualTo(1001L);
        assertThatThrownBy(() -> TimeUtils.nextTimestampMillis(1L, Long.MAX_VALUE))
                .isInstanceOf(ArithmeticException.class);
    }

    @Test
    void transactionTimeKeepsTheInstantWhenConvertedToUtc() {
        OffsetDateTime utc = TimeUtils.toUtcOffsetDateTime("2026-12-09T15:00:00+07:00");
        assertThat(utc.getOffset()).isEqualTo(ZoneOffset.UTC);
        assertThat(utc.toString()).isEqualTo("2026-12-09T08:00Z");
        assertThatThrownBy(() -> TimeUtils.toEpochMillis("invalid"))
                .isInstanceOf(java.time.format.DateTimeParseException.class);
    }
}
