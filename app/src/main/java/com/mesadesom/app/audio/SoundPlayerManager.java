package com.mesadesom.app.audio;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import com.mesadesom.app.model.SoundPad;

import java.io.File;
import java.io.IOException;

public class SoundPlayerManager {
    private static final long PROGRESS_INTERVAL_MS = 200L;
    private static final long END_PRECISION_WINDOW_MS = 250L;

    public interface Listener {
        void onStateChanged(long activePadId, PlaybackState state, int positionMs, int durationMs);

        void onProgressUpdated(long activePadId, int positionMs, int durationMs);

        void onPlaybackError(String message);
    }

    private final AudioManager audioManager;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AudioAttributes audioAttributes;

    private MediaPlayer mediaPlayer;
    private AudioFocusRequest focusRequest;
    private SoundPad activePad;
    private long activePadId = -1L;
    private PlaybackState state = PlaybackState.IDLE;
    private int currentTrimStartMs = 0;
    private int currentTrimEndMs = 0;
    private int lastDurationMs = 0;
    private int lastPositionMs = 0;

    private final AudioManager.OnAudioFocusChangeListener focusChangeListener = focusChange -> {
        if (focusChange == AudioManager.AUDIOFOCUS_LOSS || focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            if (state == PlaybackState.PLAYING) {
                pauseCurrent();
            }
        }
    };

    private final Runnable progressTicker = new Runnable() {
        @Override
        public void run() {
            if (mediaPlayer != null && state == PlaybackState.PLAYING) {
                long nextDelay = PROGRESS_INTERVAL_MS;
                try {
                    int rawPos = Math.max(0, mediaPlayer.getCurrentPosition());
                    if (currentTrimEndMs > 0 && rawPos >= currentTrimEndMs) {
                        if (activePad != null && activePad.isLoop()) {
                            seekAccurate(mediaPlayer, currentTrimStartMs);
                            mediaPlayer.start();
                            lastPositionMs = 0;
                            if (listener != null) {
                                listener.onProgressUpdated(activePadId, lastPositionMs, lastDurationMs);
                            }
                            handler.postDelayed(this, PROGRESS_INTERVAL_MS);
                            return;
                        } else {
                            stop();
                            return;
                        }
                    }

                    lastPositionMs = Math.max(0, Math.min(lastDurationMs, rawPos - currentTrimStartMs));
                    if (listener != null) {
                        listener.onProgressUpdated(activePadId, lastPositionMs, lastDurationMs);
                    }

                    if (currentTrimEndMs > 0) {
                        long remainingMs = currentTrimEndMs - rawPos;
                        if (remainingMs <= END_PRECISION_WINDOW_MS) {
                            nextDelay = Math.max(16L, remainingMs);
                        }
                    }
                } catch (IllegalStateException ignored) {
                    // Ignora caso o player esteja sendo trocado no mesmo instante.
                }
                handler.postDelayed(this, nextDelay);
            }
        }
    };

    public SoundPlayerManager(Context context, Listener listener) {
        this.audioManager = (AudioManager) context.getApplicationContext().getSystemService(Context.AUDIO_SERVICE);
        this.listener = listener;
        this.audioAttributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build();
    }

    public void onPadClicked(SoundPad pad) {
        if (pad == null) {
            return;
        }
        PlaybackDecisionEngine.Action action =
                PlaybackDecisionEngine.decideOnPadTap(activePadId, state, pad.getId());

        switch (action) {
            case PAUSE_ACTIVE:
                pauseCurrent();
                break;
            case RESUME_ACTIVE:
                resumeCurrent();
                break;
            case START_NEW_AND_CUT_PREVIOUS:
            default:
                startNewPad(pad);
                break;
        }
    }

    public void togglePlayPause() {
        if (state == PlaybackState.PLAYING) {
            pauseCurrent();
        } else if (state == PlaybackState.PAUSED) {
            resumeCurrent();
        } else if (activePad != null) {
            startNewPad(activePad);
        }
    }

    public void restartCurrent() {
        if (activePad == null) {
            return;
        }
        if (mediaPlayer == null) {
            startNewPad(activePad);
            return;
        }
        try {
            requestAudioFocus();
            seekAccurate(mediaPlayer, currentTrimStartMs);
            lastPositionMs = 0;
            mediaPlayer.start();
            state = PlaybackState.PLAYING;
            startProgressTicker();
            notifyStateChanged();
        } catch (IllegalStateException e) {
            startNewPad(activePad);
        }
    }

    public void seekTo(int relativePositionMs) {
        if (mediaPlayer == null || (state != PlaybackState.PLAYING && state != PlaybackState.PAUSED)) {
            return;
        }
        int clamped = Math.max(0, Math.min(lastDurationMs, relativePositionMs));
        try {
            seekAccurate(mediaPlayer, currentTrimStartMs + clamped);
            lastPositionMs = clamped;
            if (listener != null) {
                listener.onProgressUpdated(activePadId, lastPositionMs, lastDurationMs);
            }
        } catch (IllegalStateException ignored) {
            // Ignora seek fora de estado válido.
        }
    }

    public void stop() {
        stopProgressTicker();
        releaseMediaPlayerOnly();
        abandonAudioFocus();
        activePad = null;
        activePadId = -1L;
        state = PlaybackState.IDLE;
        currentTrimStartMs = 0;
        currentTrimEndMs = 0;
        lastPositionMs = 0;
        lastDurationMs = 0;
        notifyStateChanged();
    }

    public void updateActivePadSettings(SoundPad updatedPad) {
        if (updatedPad == null || updatedPad.getId() != activePadId) {
            return;
        }
        this.activePad = updatedPad;
        if (mediaPlayer != null) {
            try {
                float vol = SoundPad.clampVolume(updatedPad.getVolume());
                mediaPlayer.setVolume(vol, vol);
                // Loop é sempre controlado manualmente para respeitar início/fim.
                mediaPlayer.setLooping(false);

                int rawTotalMs = Math.max(mediaPlayer.getDuration(),
                        (int) Math.min(Integer.MAX_VALUE, updatedPad.getDurationMs()));
                applyTrimBounds(updatedPad, rawTotalMs);

                int rawPos = Math.max(0, mediaPlayer.getCurrentPosition());
                if (rawPos < currentTrimStartMs || (currentTrimEndMs > 0 && rawPos >= currentTrimEndMs)) {
                    seekAccurate(mediaPlayer, currentTrimStartMs);
                    lastPositionMs = 0;
                } else {
                    lastPositionMs = Math.max(0, Math.min(lastDurationMs, rawPos - currentTrimStartMs));
                }
                if (listener != null) {
                    listener.onProgressUpdated(activePadId, lastPositionMs, lastDurationMs);
                }
            } catch (IllegalStateException ignored) {
                // Ignora se player não estiver pronto.
            }
        }
    }

    public long getActivePadId() {
        return activePadId;
    }

    public PlaybackState getState() {
        return state;
    }

    public int getLastPositionMs() {
        return lastPositionMs;
    }

    public int getLastDurationMs() {
        return lastDurationMs;
    }

    public void release() {
        stopProgressTicker();
        releaseMediaPlayerOnly();
        abandonAudioFocus();
    }

    private void startNewPad(SoundPad pad) {
        stopProgressTicker();
        releaseMediaPlayerOnly();

        File audioFile = new File(pad.getFilePath());
        if (!audioFile.exists() || !audioFile.canRead()) {
            activePad = null;
            activePadId = -1L;
            state = PlaybackState.IDLE;
            currentTrimStartMs = 0;
            currentTrimEndMs = 0;
            lastPositionMs = 0;
            lastDurationMs = 0;
            notifyStateChanged();
            if (listener != null) {
                listener.onPlaybackError("Arquivo de áudio não encontrado no armazenamento interno.");
            }
            return;
        }

        requestAudioFocus();

        MediaPlayer player = new MediaPlayer();
        try {
            player.setAudioAttributes(audioAttributes);
            player.setDataSource(audioFile.getAbsolutePath());
            // Loop nativo ignora início/fim; gerenciamos manualmente.
            player.setLooping(false);
            float vol = SoundPad.clampVolume(pad.getVolume());
            player.setVolume(vol, vol);
            player.setOnCompletionListener(mp -> {
                if (activePadId == pad.getId()) {
                    if (activePad != null && activePad.isLoop()) {
                        try {
                            seekAccurate(mp, currentTrimStartMs);
                            mp.start();
                            lastPositionMs = 0;
                            startProgressTicker();
                            if (listener != null) {
                                listener.onProgressUpdated(activePadId, lastPositionMs, lastDurationMs);
                            }
                        } catch (IllegalStateException ignored) {
                            stop();
                        }
                    } else {
                        stop();
                    }
                }
            });
            player.setOnErrorListener((mp, what, extra) -> {
                if (activePadId == pad.getId()) {
                    stop();
                    if (listener != null) {
                        listener.onPlaybackError("Não foi possível reproduzir este arquivo de áudio.");
                    }
                }
                return true;
            });

            player.prepare();

            int rawTotalMs = Math.max(player.getDuration(),
                    (int) Math.min(Integer.MAX_VALUE, pad.getDurationMs()));
            applyTrimBounds(pad, rawTotalMs);

            if (currentTrimStartMs > 0) {
                seekAccurate(player, currentTrimStartMs);
            }
            player.start();

            this.mediaPlayer = player;
            this.activePad = pad;
            this.activePadId = pad.getId();
            this.state = PlaybackState.PLAYING;
            this.lastPositionMs = 0;

            startProgressTicker();
            notifyStateChanged();
        } catch (IOException | IllegalStateException | SecurityException e) {
            player.release();
            abandonAudioFocus();
            activePad = null;
            activePadId = -1L;
            state = PlaybackState.IDLE;
            currentTrimStartMs = 0;
            currentTrimEndMs = 0;
            lastPositionMs = 0;
            lastDurationMs = 0;
            notifyStateChanged();
            if (listener != null) {
                listener.onPlaybackError("Erro ao abrir o áudio: " + e.getMessage());
            }
        }
    }

    private void applyTrimBounds(SoundPad pad, int rawTotalMs) {
        if (rawTotalMs <= 0) {
            currentTrimStartMs = 0;
            currentTrimEndMs = 0;
            lastDurationMs = 0;
            return;
        }
        int minSeg = (int) Math.min(SoundPad.MIN_TRIM_SEGMENT_MS, rawTotalMs);
        long requestedStart = Math.max(0L, pad.getTrimStartMs());
        long requestedEnd = pad.getTrimEndMs();

        int clampedStart = (int) Math.min(requestedStart, Math.max(0, rawTotalMs - minSeg));
        int clampedEnd;
        if (requestedEnd <= 0L || requestedEnd > rawTotalMs) {
            clampedEnd = rawTotalMs;
        } else {
            clampedEnd = (int) Math.max(clampedStart + minSeg, Math.min(rawTotalMs, requestedEnd));
        }

        currentTrimStartMs = clampedStart;
        currentTrimEndMs = clampedEnd;
        lastDurationMs = Math.max(1, currentTrimEndMs - currentTrimStartMs);
    }

    private void seekAccurate(MediaPlayer mp, int targetMs) {
        int safeMs = Math.max(0, targetMs);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            mp.seekTo(safeMs, MediaPlayer.SEEK_CLOSEST);
        } else {
            mp.seekTo(safeMs);
        }
    }

    private void pauseCurrent() {
        if (mediaPlayer == null || state != PlaybackState.PLAYING) {
            return;
        }
        try {
            int rawPos = Math.max(0, mediaPlayer.getCurrentPosition());
            lastPositionMs = Math.max(0, Math.min(lastDurationMs, rawPos - currentTrimStartMs));
            mediaPlayer.pause();
            state = PlaybackState.PAUSED;
            stopProgressTicker();
            notifyStateChanged();
        } catch (IllegalStateException e) {
            stop();
        }
    }

    private void resumeCurrent() {
        if (mediaPlayer == null || state != PlaybackState.PAUSED) {
            return;
        }
        try {
            requestAudioFocus();
            int rawPos = Math.max(0, mediaPlayer.getCurrentPosition());
            if (currentTrimEndMs > 0 && rawPos >= currentTrimEndMs - 50) {
                seekAccurate(mediaPlayer, currentTrimStartMs);
                lastPositionMs = 0;
            }
            mediaPlayer.start();
            state = PlaybackState.PLAYING;
            startProgressTicker();
            notifyStateChanged();
        } catch (IllegalStateException e) {
            if (activePad != null) {
                startNewPad(activePad);
            } else {
                stop();
            }
        }
    }

    private void releaseMediaPlayerOnly() {
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
            } catch (IllegalStateException ignored) {
                // Já parado.
            }
            try {
                mediaPlayer.reset();
            } catch (IllegalStateException ignored) {
                // Ignorado.
            }
            mediaPlayer.release();
            mediaPlayer = null;
        }
    }

    private void requestAudioFocus() {
        if (audioManager == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (focusRequest == null) {
                focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(audioAttributes)
                        .setOnAudioFocusChangeListener(focusChangeListener, handler)
                        .build();
            }
            audioManager.requestAudioFocus(focusRequest);
        } else {
            //noinspection deprecation
            audioManager.requestAudioFocus(focusChangeListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
        }
    }

    private void abandonAudioFocus() {
        if (audioManager == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (focusRequest != null) {
                audioManager.abandonAudioFocusRequest(focusRequest);
            }
        } else {
            //noinspection deprecation
            audioManager.abandonAudioFocus(focusChangeListener);
        }
    }

    private void startProgressTicker() {
        stopProgressTicker();
        handler.postDelayed(progressTicker, PROGRESS_INTERVAL_MS);
    }

    private void stopProgressTicker() {
        handler.removeCallbacks(progressTicker);
    }

    private void notifyStateChanged() {
        if (listener != null) {
            listener.onStateChanged(activePadId, state, lastPositionMs, lastDurationMs);
        }
    }
}
