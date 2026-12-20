package com.mesadesom.app.model;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SoundPadTrimTest {

    @Test
    public void defaultPadHasNoCustomTrim() {
        SoundPad pad = new SoundPad();
        pad.setDurationMs(90_000L);
        assertEquals(0L, pad.getEffectiveStartMs());
        assertEquals(90_000L, pad.getEffectiveEndMs());
        assertEquals(90_000L, pad.getEffectiveDurationMs());
        assertFalse(pad.hasCustomTrim());
    }

    @Test
    public void customStartAndEndCalculateEffectiveDuration() {
        SoundPad pad = new SoundPad();
        pad.setDurationMs(120_000L);
        pad.setTrimStartMs(10_500L);
        pad.setTrimEndMs(65_200L);

        assertEquals(10_500L, pad.getEffectiveStartMs());
        assertEquals(65_200L, pad.getEffectiveEndMs());
        assertEquals(54_700L, pad.getEffectiveDurationMs());
        assertTrue(pad.hasCustomTrim());
    }

    @Test
    public void trimRespectsMinimumSegmentDuration() {
        SoundPad pad = new SoundPad();
        pad.setDurationMs(10_000L);
        pad.setTrimStartMs(9_950L);
        pad.setTrimEndMs(9_980L);

        assertEquals(9_800L, pad.getEffectiveStartMs());
        assertEquals(10_000L, pad.getEffectiveEndMs());
        assertEquals(SoundPad.MIN_TRIM_SEGMENT_MS, pad.getEffectiveDurationMs());
        assertTrue(pad.hasCustomTrim());
    }

    @Test
    public void endBeyondDurationClampsToTotalDuration() {
        SoundPad pad = new SoundPad();
        pad.setDurationMs(30_000L);
        pad.setTrimStartMs(5_000L);
        pad.setTrimEndMs(50_000L);

        assertEquals(5_000L, pad.getEffectiveStartMs());
        assertEquals(30_000L, pad.getEffectiveEndMs());
        assertEquals(25_000L, pad.getEffectiveDurationMs());
        assertTrue(pad.hasCustomTrim());
    }

    @Test
    public void veryShortAudioHandlesTrimGracefully() {
        SoundPad pad = new SoundPad();
        pad.setDurationMs(120L);
        pad.setTrimStartMs(50L);
        pad.setTrimEndMs(80L);

        assertEquals(0L, pad.getEffectiveStartMs());
        assertEquals(120L, pad.getEffectiveEndMs());
        assertEquals(120L, pad.getEffectiveDurationMs());
        assertFalse(pad.hasCustomTrim());
    }
}
