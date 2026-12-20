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
}
