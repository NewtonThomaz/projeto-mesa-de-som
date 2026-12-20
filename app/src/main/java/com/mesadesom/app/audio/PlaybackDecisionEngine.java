package com.mesadesom.app.audio;

public final class PlaybackDecisionEngine {
    public enum Action {
        START_NEW_AND_CUT_PREVIOUS,
        PAUSE_ACTIVE,
        RESUME_ACTIVE
    }

    private PlaybackDecisionEngine() {
    }

    public static Action decideOnPadTap(long activePadId, PlaybackState currentState, long tappedPadId) {
        if (activePadId == tappedPadId && currentState == PlaybackState.PLAYING) {
            return Action.PAUSE_ACTIVE;
        }
        if (activePadId == tappedPadId && currentState == PlaybackState.PAUSED) {
            return Action.RESUME_ACTIVE;
        }
        return Action.START_NEW_AND_CUT_PREVIOUS;
    }
}
