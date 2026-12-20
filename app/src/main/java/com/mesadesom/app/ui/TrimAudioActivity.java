package com.mesadesom.app.ui;

import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.mesadesom.app.R;
import com.mesadesom.app.audio.WaveformExtractor;
import com.mesadesom.app.data.PadDatabaseHelper;
import com.mesadesom.app.model.SoundPad;
import com.mesadesom.app.ui.view.WaveformOverviewView;
import com.mesadesom.app.ui.view.WaveformTrimmerView;
import com.mesadesom.app.util.TimeFormatter;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TrimAudioActivity extends AppCompatActivity {
    public static final String EXTRA_PAD_ID = "extra_pad_id";
    public static final String EXTRA_QUEUE_INDEX = "extra_queue_index";
    public static final String EXTRA_QUEUE_TOTAL = "extra_queue_total";
    private static final long PLAYHEAD_TICK_MS = 33L;
    private static final long END_PREVIEW_LEAD_MS = 3_000L;

    private TextView textTrimTitle;
    private TextView textTrimStartValue;
    private TextView textTrimDurationValue;
    private TextView textTrimEndValue;
    private WaveformOverviewView waveformOverview;
    private WaveformTrimmerView waveformTrimmer;
    private LinearLayout loadingWaveformBanner;
    private ImageButton btnTrimPlayPause;

    private PadDatabaseHelper dbHelper;
    private SoundPad pad;
    private MediaPlayer previewPlayer;
    private WaveformExtractor waveformExtractor;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private long totalDurationMs = 1L;
    private long trimStartMs = 0L;
    private long trimEndMs = 1L;
    private long playheadMs = 0L;
    private boolean isPlaying = false;

    private final Runnable playheadTicker = new Runnable() {
        @Override
        public void run() {
            if (!isPlaying || previewPlayer == null) {
                return;
            }
            try {
                int currentMs = Math.max(0, previewPlayer.getCurrentPosition());
                if (currentMs >= trimEndMs) {
                    pausePreview();
                    playheadMs = trimStartMs;
                    seekAccurate(previewPlayer, (int) trimStartMs);
                    syncViews();
                    return;
                }
                playheadMs = currentMs;
                waveformTrimmer.setPlayheadMs(playheadMs);
                waveformTrimmer.ensureTimestampVisible(playheadMs);
                syncOverview();
                long remainingMs = trimEndMs - currentMs;
                long delay = Math.min(PLAYHEAD_TICK_MS, Math.max(16L, remainingMs));
                handler.postDelayed(this, delay);
            } catch (IllegalStateException ignored) {
                pausePreview();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_trim_audio);

        applyEdgeToEdgeInsets();
        bindViews();

        dbHelper = new PadDatabaseHelper(this);
        long padId = getIntent().getLongExtra(EXTRA_PAD_ID, -1L);
        pad = dbHelper.getPadById(padId);
        if (pad == null || pad.getFilePath() == null || !new File(pad.getFilePath()).exists()) {
            Toast.makeText(this, R.string.trim_load_error, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        int queueIndex = getIntent().getIntExtra(EXTRA_QUEUE_INDEX, 0);
        int queueTotal = getIntent().getIntExtra(EXTRA_QUEUE_TOTAL, 0);
        if (queueTotal > 1 && queueIndex > 0) {
            textTrimTitle.setText("(" + queueIndex + "/" + queueTotal + ") " + pad.getTitle());
        } else {
            textTrimTitle.setText(pad.getTitle());
        }
        totalDurationMs = Math.max(SoundPad.MIN_TRIM_SEGMENT_MS, pad.getDurationMs());
        trimStartMs = pad.getEffectiveStartMs();
        trimEndMs = (pad.getDurationMs() > 0L) ? pad.getEffectiveEndMs() : totalDurationMs;
        playheadMs = trimStartMs;

        setupListeners();
        initPreviewPlayer();
        syncLabels();
        syncViews();
        startWaveformExtraction();
    }

    private void applyEdgeToEdgeInsets() {
        View root = findViewById(R.id.trimRoot);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private void bindViews() {
        textTrimTitle = findViewById(R.id.textTrimTitle);
        textTrimStartValue = findViewById(R.id.textTrimStartValue);
        textTrimDurationValue = findViewById(R.id.textTrimDurationValue);
        textTrimEndValue = findViewById(R.id.textTrimEndValue);
        waveformOverview = findViewById(R.id.waveformOverview);
        waveformTrimmer = findViewById(R.id.waveformTrimmer);
        loadingWaveformBanner = findViewById(R.id.loadingWaveformBanner);
        btnTrimPlayPause = findViewById(R.id.btnTrimPlayPause);
    }

    private void setupListeners() {
        ImageButton btnBack = findViewById(R.id.btnTrimBack);
        MaterialButton btnReset = findViewById(R.id.btnTrimReset);
        MaterialButton btnSave = findViewById(R.id.btnTrimSave);
        ImageButton btnZoomOut = findViewById(R.id.btnTrimZoomOut);
        ImageButton btnGoStart = findViewById(R.id.btnTrimGoStart);
        ImageButton btnStepEnd = findViewById(R.id.btnTrimStepEnd);
        ImageButton btnZoomIn = findViewById(R.id.btnTrimZoomIn);

        btnBack.setOnClickListener(v -> finish());
        btnReset.setOnClickListener(v -> resetTrimAndZoom());
        btnSave.setOnClickListener(v -> saveAndFinish());

        btnZoomOut.setOnClickListener(v -> waveformTrimmer.zoomOut());
        btnZoomIn.setOnClickListener(v -> waveformTrimmer.zoomIn());

        btnGoStart.setOnClickListener(v -> {
            playheadMs = trimStartMs;
            if (previewPlayer != null) {
                seekAccurate(previewPlayer, (int) trimStartMs);
            }
            waveformTrimmer.centerOnTimestamp(trimStartMs);
            waveformTrimmer.setPlayheadMs(playheadMs);
            syncOverview();
        });

        btnStepEnd.setOnClickListener(v -> {
            long previewStart = Math.max(trimStartMs, trimEndMs - END_PREVIEW_LEAD_MS);
            playheadMs = previewStart;
            if (previewPlayer != null) {
                seekAccurate(previewPlayer, (int) previewStart);
            }
            waveformTrimmer.centerOnTimestamp(trimEndMs);
            waveformTrimmer.setPlayheadMs(playheadMs);
            syncOverview();
        });

        btnTrimPlayPause.setOnClickListener(v -> togglePreviewPlayback());

        waveformOverview.setOnOverviewSeekListener(centerMs -> {
            if (waveformTrimmer.getZoomFactor() > 1.01f) {
                waveformTrimmer.centerOnTimestamp(centerMs);
            } else {
                long clamped = Math.max(trimStartMs, Math.min(trimEndMs, centerMs));
                playheadMs = clamped;
                if (previewPlayer != null) {
                    seekAccurate(previewPlayer, (int) clamped);
                }
                waveformTrimmer.setPlayheadMs(playheadMs);
                syncOverview();
            }
        });

        waveformTrimmer.setOnTrimChangeListener(new WaveformTrimmerView.OnTrimChangeListener() {
            @Override
            public void onTrimChanged(long newStartMs, long newEndMs, boolean fromStartHandle) {
                trimStartMs = newStartMs;
                trimEndMs = newEndMs;

                if (fromStartHandle) {
                    playheadMs = trimStartMs;
                    if (previewPlayer != null && !isPlaying) {
                        seekAccurate(previewPlayer, (int) trimStartMs);
                    }
                } else {
                    if (playheadMs > trimEndMs) {
                        playheadMs = trimEndMs;
                        if (previewPlayer != null && isPlaying) {
                            pausePreview();
                        }
                    }
                }
                waveformTrimmer.setPlayheadMs(playheadMs);
                syncLabels();
                syncOverview();
            }

            @Override
            public void onPlayheadScrubbed(long newPlayheadMs) {
                playheadMs = Math.max(0L, Math.min(totalDurationMs, newPlayheadMs));
                if (previewPlayer != null) {
                    seekAccurate(previewPlayer, (int) playheadMs);
                }
                syncOverview();
            }

            @Override
            public void onViewportChanged(long viewportStartMs, long viewportEndMs, float zoomFactor) {
                waveformOverview.updateState(trimStartMs, trimEndMs, playheadMs,
                        viewportStartMs, viewportEndMs, zoomFactor);
            }
        });
    }

    private void initPreviewPlayer() {
        MediaPlayer player = new MediaPlayer();
        try {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build();
            player.setAudioAttributes(attrs);
            player.setDataSource(pad.getFilePath());
            float vol = SoundPad.clampVolume(pad.getVolume());
            player.setVolume(vol, vol);
            player.setLooping(false);
            player.setOnCompletionListener(mp -> {
                pausePreview();
                playheadMs = trimStartMs;
                seekAccurate(mp, (int) trimStartMs);
                syncViews();
            });
            player.prepare();

            int realDuration = player.getDuration();
            if (realDuration > 0) {
                boolean wasAtFullEnd = (pad.getTrimEndMs() <= 0L || pad.getTrimEndMs() >= totalDurationMs);
                totalDurationMs = realDuration;
                pad.setDurationMs(realDuration);
                if (wasAtFullEnd || trimEndMs > totalDurationMs) {
                    trimEndMs = totalDurationMs;
                }
                trimStartMs = Math.max(0L, Math.min(trimStartMs, Math.max(0L, totalDurationMs - SoundPad.MIN_TRIM_SEGMENT_MS)));
                trimEndMs = Math.max(trimStartMs + Math.min(SoundPad.MIN_TRIM_SEGMENT_MS, totalDurationMs), trimEndMs);
                playheadMs = Math.max(trimStartMs, Math.min(trimEndMs, playheadMs));
            }
            seekAccurate(player, (int) playheadMs);
            previewPlayer = player;
        } catch (IOException | IllegalStateException e) {
            player.release();
            previewPlayer = null;
            Toast.makeText(this, R.string.trim_load_error, Toast.LENGTH_LONG).show();
        }
    }

    private void startWaveformExtraction() {
        loadingWaveformBanner.setVisibility(View.VISIBLE);
        waveformOverview.setWaveformData(new float[0], totalDurationMs);
        waveformTrimmer.setWaveformData(new float[0], totalDurationMs);
        waveformTrimmer.setTrimBounds(trimStartMs, trimEndMs);

        waveformExtractor = new WaveformExtractor(this);
        final String path = pad.getFilePath();
        final long duration = totalDurationMs;

        executor.execute(() -> waveformExtractor.extract(path, duration, new WaveformExtractor.Callback() {
            @Override
            public void onPartialWaveform(float[] peaks) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    waveformOverview.setWaveformData(peaks, totalDurationMs);
                    waveformTrimmer.setWaveformData(peaks, totalDurationMs);
                    waveformTrimmer.setTrimBounds(trimStartMs, trimEndMs);
                    syncViews();
                });
            }

            @Override
            public void onWaveformReady(float[] peaks) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    loadingWaveformBanner.setVisibility(View.GONE);
                    waveformOverview.setWaveformData(peaks, totalDurationMs);
                    waveformTrimmer.setWaveformData(peaks, totalDurationMs);
                    waveformTrimmer.setTrimBounds(trimStartMs, trimEndMs);
                    syncViews();
                });
            }
        }));
    }

    private void togglePreviewPlayback() {
        if (previewPlayer == null) {
            return;
        }
        if (isPlaying) {
            pausePreview();
        } else {
            startPreview();
        }
    }

    private void startPreview() {
        if (previewPlayer == null) {
            return;
        }
        try {
            if (playheadMs < trimStartMs || playheadMs >= trimEndMs - 100L) {
                playheadMs = trimStartMs;
            }
            seekAccurate(previewPlayer, (int) playheadMs);
            previewPlayer.start();
            isPlaying = true;
            btnTrimPlayPause.setImageResource(R.drawable.ic_pause);
            handler.removeCallbacks(playheadTicker);
            handler.postDelayed(playheadTicker, PLAYHEAD_TICK_MS);
        } catch (IllegalStateException e) {
            pausePreview();
        }
    }

    private void pausePreview() {
        isPlaying = false;
        handler.removeCallbacks(playheadTicker);
        btnTrimPlayPause.setImageResource(R.drawable.ic_play);
        if (previewPlayer != null) {
            try {
                if (previewPlayer.isPlaying()) {
                    previewPlayer.pause();
                }
            } catch (IllegalStateException ignored) {
                // Ignora caso já parado.
            }
        }
    }

    private void resetTrimAndZoom() {
        pausePreview();
        trimStartMs = 0L;
        trimEndMs = totalDurationMs;
        playheadMs = 0L;
        if (previewPlayer != null) {
            seekAccurate(previewPlayer, 0);
        }
        waveformTrimmer.setTrimBounds(trimStartMs, trimEndMs);
        waveformTrimmer.resetZoom();
        syncLabels();
        syncViews();
    }

    private void saveAndFinish() {
        pausePreview();
        long savedStart = Math.max(0L, trimStartMs);
        long savedEnd = (trimEndMs >= totalDurationMs - 50L) ? 0L : trimEndMs;
        pad.setDurationMs(totalDurationMs);
        pad.setTrimStartMs(savedStart);
        pad.setTrimEndMs(savedEnd);
        dbHelper.updatePad(pad);
        Toast.makeText(this, R.string.trim_saved, Toast.LENGTH_SHORT).show();
        setResult(RESULT_OK);
        finish();
    }

    private void syncLabels() {
        long duration = Math.max(0L, trimEndMs - trimStartMs);
        textTrimStartValue.setText(TimeFormatter.formatPreciseDuration(trimStartMs));
        textTrimDurationValue.setText(TimeFormatter.formatPreciseDuration(duration));
        textTrimEndValue.setText(TimeFormatter.formatPreciseDuration(trimEndMs));
    }

    private void syncViews() {
        waveformTrimmer.setTrimBounds(trimStartMs, trimEndMs);
        waveformTrimmer.setPlayheadMs(playheadMs);
        syncOverview();
    }

    private void syncOverview() {
        waveformOverview.updateState(trimStartMs, trimEndMs, playheadMs,
                waveformTrimmer.getViewportStartMs(),
                waveformTrimmer.getViewportEndMs(),
                waveformTrimmer.getZoomFactor());
    }

    private void seekAccurate(MediaPlayer mp, int targetMs) {
        int safe = Math.max(0, Math.min((int) totalDurationMs, targetMs));
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                mp.seekTo(safe, MediaPlayer.SEEK_CLOSEST);
            } else {
                mp.seekTo(safe);
            }
        } catch (IllegalStateException ignored) {
            // Ignora seek fora de estado válido.
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        pausePreview();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(playheadTicker);
        if (waveformExtractor != null) {
            waveformExtractor.cancel();
        }
        if (previewPlayer != null) {
            previewPlayer.release();
            previewPlayer = null;
        }
        executor.shutdownNow();
    }
}
