package com.mesadesom.app.audio;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class PlaybackDecisionEngineTest {

    @Test
    public void tapWhenIdleStartsNewSound() {
        PlaybackDecisionEngine.Action action =
                PlaybackDecisionEngine.decideOnPadTap(-1L, PlaybackState.IDLE, 10L);
        assertEquals(PlaybackDecisionEngine.Action.START_NEW_AND_CUT_PREVIOUS, action);
    }

    @Test
    public void tapSamePadWhenPlayingPausesActive() {
        PlaybackDecisionEngine.Action action =
                PlaybackDecisionEngine.decideOnPadTap(10L, PlaybackState.PLAYING, 10L);
        assertEquals(PlaybackDecisionEngine.Action.PAUSE_ACTIVE, action);
    }

    @Test
    public void tapSamePadWhenPausedResumesActive() {
        PlaybackDecisionEngine.Action action =
                PlaybackDecisionEngine.decideOnPadTap(10L, PlaybackState.PAUSED, 10L);
        assertEquals(PlaybackDecisionEngine.Action.RESUME_ACTIVE, action);
    }

    @Test
    public void tapDifferentPadWhenPlayingCutsPreviousAndStartsNew() {
        PlaybackDecisionEngine.Action action =
                PlaybackDecisionEngine.decideOnPadTap(10L, PlaybackState.PLAYING, 20L);
        assertEquals(PlaybackDecisionEngine.Action.START_NEW_AND_CUT_PREVIOUS, action);
    }

    @Test
    public void tapDifferentPadWhenPausedDiscardsPausedAndStartsNew() {
        PlaybackDecisionEngine.Action action =
                PlaybackDecisionEngine.decideOnPadTap(10L, PlaybackState.PAUSED, 20L);
        assertEquals(PlaybackDecisionEngine.Action.START_NEW_AND_CUT_PREVIOUS, action);
    }
}
