package com.mesadesom.app.util;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class TimeFormatterTest {

    @Test
    public void formatsZeroAndNegativeAsZeroSeconds() {
        assertEquals("00:00", TimeFormatter.formatDuration(0L));
        assertEquals("00:00", TimeFormatter.formatDuration(-5000L));
    }

    @Test
    public void formatsShortAudio() {
        assertEquals("00:09", TimeFormatter.formatDuration(9_500L));
        assertEquals("00:45", TimeFormatter.formatDuration(45_000L));
    }

    @Test
    public void formatsAudioLongerThanOneMinute() {
        assertEquals("01:05", TimeFormatter.formatDuration(65_000L));
        assertEquals("12:34", TimeFormatter.formatDuration((12 * 60 + 34) * 1000L));
    }

    @Test
    public void formatsAudioLongerThanOneHour() {
        long ms = (1 * 3600 + 2 * 60 + 3) * 1000L;
        assertEquals("01:02:03", TimeFormatter.formatDuration(ms));
    }

    @Test
    public void formatsPreciseDurationWithTenths() {
        assertEquals("00:00.0", TimeFormatter.formatPreciseDuration(-100L));
        assertEquals("00:02.4", TimeFormatter.formatPreciseDuration(2_450L));
        assertEquals("01:35.8", TimeFormatter.formatPreciseDuration(95_890L));
        assertEquals("01:02:03.5", TimeFormatter.formatPreciseDuration((3600 + 120 + 3) * 1000L + 500L));
    }

    @Test
    public void formatsRulerLabels() {
        assertEquals("0:02", TimeFormatter.formatRulerLabel(2_000L, false));
        assertEquals("0:04", TimeFormatter.formatRulerLabel(4_000L, false));
        assertEquals("1:30", TimeFormatter.formatRulerLabel(90_000L, false));
        assertEquals("0:02.5", TimeFormatter.formatRulerLabel(2_500L, true));
        assertEquals("1:05:00", TimeFormatter.formatRulerLabel(3_900_000L, false));
    }
}
