package com.mesadesom.app.ui;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.mesadesom.app.R;
import com.mesadesom.app.audio.PlaybackState;
import com.mesadesom.app.audio.SoundPlayerManager;
import com.mesadesom.app.data.AudioStorageManager;
import com.mesadesom.app.data.PadDatabaseHelper;
import com.mesadesom.app.model.SoundPad;
import com.mesadesom.app.util.TimeFormatter;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity implements SoundPadAdapter.OnPadInteractionListener, SoundPlayerManager.Listener {
    private static final String[] AUDIO_MIME_TYPES = new String[]{"audio/*"};

    private MaterialToolbar toolbar;
    private LinearLayout importProgressContainer;
    private TextView textImportStatus;
    private LinearProgressIndicator importProgressBar;
    private RecyclerView recyclerPads;
    private LinearLayout emptyStateView;
    private ExtendedFloatingActionButton fabAddSound;

    private MaterialCardView nowPlayingDeck;
    private View deckColorDot;
    private TextView textDeckTitle;
    private TextView textDeckStatus;
    private SeekBar seekDeckProgress;
    private TextView textDeckTime;
    private MaterialButton btnDeckPlayPause;

    private GridLayoutManager gridLayoutManager;
    private SoundPadAdapter adapter;
    private PadDatabaseHelper dbHelper;
    private AudioStorageManager storageManager;
    private SoundPlayerManager playerManager;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();

    private final List<SoundPad> currentPads = new ArrayList<>();
    private final ArrayDeque<Long> pendingTrimPadIds = new ArrayDeque<>();
    private SoundPad padPendingReplacement = null;
    private AlertDialog currentEditDialog = null;
    private boolean userSeekingDeck = false;
    private boolean isImporting = false;

    private final ActivityResultLauncher<String[]> importMultipleAudiosLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
                if (uris != null && !uris.isEmpty()) {
                    importAudioUris(uris);
                }
            });

    private final ActivityResultLauncher<String[]> replaceAudioLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                SoundPad target = padPendingReplacement;
                padPendingReplacement = null;
                if (uri != null && target != null) {
                    replaceAudioForPad(target, uri);
                }
            });

    private final ActivityResultLauncher<Intent> trimAudioLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                loadPadsFromDatabase();
                openNextPendingTrimmer();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        dbHelper = new PadDatabaseHelper(this);
        storageManager = new AudioStorageManager(this);
        playerManager = new SoundPlayerManager(this, this);

        bindViews();
        applyEdgeToEdgeInsets();
        setupToolbar();
        setupRecyclerView();
        setupDeckControls();
        setupButtons();

        loadPadsFromDatabase();
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (gridLayoutManager != null) {
            gridLayoutManager.setSpanCount(calculateSpanCount(newConfig));
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (currentEditDialog != null && currentEditDialog.isShowing()) {
            currentEditDialog.dismiss();
        }
        if (playerManager != null) {
            playerManager.release();
        }
        ioExecutor.shutdown();
    }

    private void bindViews() {
        toolbar = findViewById(R.id.toolbar);
        importProgressContainer = findViewById(R.id.importProgressContainer);
        textImportStatus = findViewById(R.id.textImportStatus);
        importProgressBar = findViewById(R.id.importProgressBar);
        recyclerPads = findViewById(R.id.recyclerPads);
        emptyStateView = findViewById(R.id.emptyStateView);
        fabAddSound = findViewById(R.id.fabAddSound);

        nowPlayingDeck = findViewById(R.id.nowPlayingDeck);
        deckColorDot = findViewById(R.id.deckColorDot);
        textDeckTitle = findViewById(R.id.textDeckTitle);
        textDeckStatus = findViewById(R.id.textDeckStatus);
        seekDeckProgress = findViewById(R.id.seekDeckProgress);
        textDeckTime = findViewById(R.id.textDeckTime);
        btnDeckPlayPause = findViewById(R.id.btnDeckPlayPause);
    }

    private void applyEdgeToEdgeInsets() {
        View root = findViewById(R.id.rootContainer);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private void setupToolbar() {
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_import_audio) {
                openMultiAudioPicker();
                return true;
            }
            return false;
        });
    }

    private void setupRecyclerView() {
        adapter = new SoundPadAdapter(this);
        gridLayoutManager = new GridLayoutManager(this, calculateSpanCount(getResources().getConfiguration()));
        recyclerPads.setLayoutManager(gridLayoutManager);
        recyclerPads.setAdapter(adapter);
    }

    private int calculateSpanCount(Configuration config) {
        int widthDp = config.screenWidthDp;
        if (widthDp >= 840) {
            return 4;
        }
        if (widthDp >= 600) {
            return 3;
        }
        return 2;
    }

    private void setupButtons() {
        MaterialButton btnEmptyImport = findViewById(R.id.btnEmptyImport);
        btnEmptyImport.setOnClickListener(v -> openMultiAudioPicker());
        fabAddSound.setOnClickListener(v -> openMultiAudioPicker());
    }

    private void setupDeckControls() {
        ImageButton btnDeckRestart = findViewById(R.id.btnDeckRestart);
        ImageButton btnDeckStop = findViewById(R.id.btnDeckStop);

        btnDeckPlayPause.setOnClickListener(v -> playerManager.togglePlayPause());
        btnDeckRestart.setOnClickListener(v -> playerManager.restartCurrent());
        btnDeckStop.setOnClickListener(v -> playerManager.stop());

        seekDeckProgress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    int duration = playerManager.getLastDurationMs();
                    if (duration > 0) {
                        int previewPos = (int) ((progress * (long) duration) / 1000L);
                        textDeckTime.setText(TimeFormatter.formatDuration(previewPos) + " / " + TimeFormatter.formatDuration(duration));
                    }
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                userSeekingDeck = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                userSeekingDeck = false;
                int duration = playerManager.getLastDurationMs();
                if (duration > 0) {
                    int targetPos = (int) ((seekBar.getProgress() * (long) duration) / 1000L);
                    playerManager.seekTo(targetPos);
                }
            }
        });
    }

    private void openMultiAudioPicker() {
        if (isImporting) {
            return;
        }
        importMultipleAudiosLauncher.launch(AUDIO_MIME_TYPES);
    }

    private void loadPadsFromDatabase() {
        ioExecutor.execute(() -> {
            List<SoundPad> loaded = dbHelper.getAllPads();
            runOnUiThread(() -> {
                currentPads.clear();
                currentPads.addAll(loaded);
                adapter.setPads(currentPads);
                updateEmptyAndHeaderState();
            });
        });
    }

    private void importAudioUris(List<Uri> uris) {
        isImporting = true;
        final int total = uris.size();
        importProgressContainer.setVisibility(View.VISIBLE);
        importProgressBar.setIndeterminate(false);
        importProgressBar.setMax(total);
        importProgressBar.setProgress(0);
        textImportStatus.setText(getString(R.string.importing_progress, 1, total));
        fabAddSound.setEnabled(false);

        final int startIndex = currentPads.size();

        ioExecutor.execute(() -> {
            int successCount = 0;
            int failCount = 0;
            long now = System.currentTimeMillis();
            List<Long> importedIds = new ArrayList<>();

            for (int i = 0; i < total; i++) {
                final int currentNumber = i + 1;
                runOnUiThread(() -> textImportStatus.setText(getString(R.string.importing_progress, currentNumber, total)));

                Uri uri = uris.get(i);
                try {
                    AudioStorageManager.ImportedAudio imported = storageManager.importAudioFromUri(uri);
                    SoundPad pad = new SoundPad();
                    pad.setTitle(imported.title);
                    pad.setFilePath(imported.filePath);
                    pad.setOriginalFileName(imported.originalFileName);
                    pad.setDurationMs(imported.durationMs);
                    pad.setColorHex(SoundPad.colorForIndex(startIndex + successCount));
                    pad.setVolume(1.0f);
                    pad.setLoop(false);
                    pad.setSortOrder(startIndex + successCount);
                    pad.setCreatedAt(now + i);
                    pad.setTrimStartMs(0L);
                    pad.setTrimEndMs(0L);

                    long id = dbHelper.insertPad(pad);
                    if (id > 0) {
                        pad.setId(id);
                        importedIds.add(id);
                        successCount++;
                    } else {
                        storageManager.deleteLocalFile(imported.filePath);
                        failCount++;
                    }
                } catch (IOException | RuntimeException e) {
                    failCount++;
                }

                final int progressDone = i + 1;
                runOnUiThread(() -> importProgressBar.setProgress(progressDone));
            }

            List<SoundPad> updatedList = dbHelper.getAllPads();
            final int finalSuccess = successCount;
            final int finalFail = failCount;

            runOnUiThread(() -> {
                isImporting = false;
                importProgressContainer.setVisibility(View.GONE);
                fabAddSound.setEnabled(true);

                currentPads.clear();
                currentPads.addAll(updatedList);
                adapter.setPads(currentPads);
                updateEmptyAndHeaderState();

                if (finalFail > 0 && finalSuccess > 0) {
                    Toast.makeText(this, getString(R.string.import_error_partial, finalSuccess, finalFail), Toast.LENGTH_LONG).show();
                }

                if (!importedIds.isEmpty()) {
                    pendingTrimPadIds.clear();
                    pendingTrimPadIds.addAll(importedIds);
                    openNextPendingTrimmer();
                } else {
                    Toast.makeText(this, R.string.import_error_single, Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void replaceAudioForPad(SoundPad targetPad, Uri uri) {
        isImporting = true;
        importProgressContainer.setVisibility(View.VISIBLE);
        importProgressBar.setIndeterminate(true);
        textImportStatus.setText(R.string.importing_replace);
        fabAddSound.setEnabled(false);

        final boolean wasActive = (playerManager.getActivePadId() == targetPad.getId());
        if (wasActive) {
            playerManager.stop();
        }

        final String oldPath = targetPad.getFilePath();

        ioExecutor.execute(() -> {
            try {
                AudioStorageManager.ImportedAudio imported = storageManager.importAudioFromUri(uri);
                targetPad.setFilePath(imported.filePath);
                targetPad.setOriginalFileName(imported.originalFileName);
                targetPad.setDurationMs(imported.durationMs);
                targetPad.setTrimStartMs(0L);
                targetPad.setTrimEndMs(0L);
                dbHelper.updatePad(targetPad);
                storageManager.deleteLocalFile(oldPath);

                List<SoundPad> updatedList = dbHelper.getAllPads();
                runOnUiThread(() -> {
                    isImporting = false;
                    importProgressContainer.setVisibility(View.GONE);
                    fabAddSound.setEnabled(true);
                    currentPads.clear();
                    currentPads.addAll(updatedList);
                    adapter.setPads(currentPads);
                    openTrimmer(targetPad);
                });
            } catch (IOException | RuntimeException e) {
                runOnUiThread(() -> {
                    isImporting = false;
                    importProgressContainer.setVisibility(View.GONE);
                    fabAddSound.setEnabled(true);
                    Toast.makeText(this, R.string.import_error_single, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void updateEmptyAndHeaderState() {
        int count = currentPads.size();
        if (count == 0) {
            emptyStateView.setVisibility(View.VISIBLE);
            recyclerPads.setVisibility(View.GONE);
            toolbar.setSubtitle(R.string.subtitle_empty);
        } else if (count == 1) {
            emptyStateView.setVisibility(View.GONE);
            recyclerPads.setVisibility(View.VISIBLE);
            toolbar.setSubtitle(getString(R.string.subtitle_count_one, count));
        } else {
            emptyStateView.setVisibility(View.GONE);
            recyclerPads.setVisibility(View.VISIBLE);
            toolbar.setSubtitle(getString(R.string.subtitle_count_many, count));
        }
    }

    @Override
    public void onPadClick(SoundPad pad) {
        playerManager.onPadClicked(pad);
    }

    @Override
    public void onPadTrimClick(SoundPad pad) {
        openTrimmer(pad);
    }

    @Override
    public void onPadOptionsClick(SoundPad pad) {
        showEditPadDialog(pad);
    }

    private void openTrimmer(SoundPad pad) {
        if (pad == null) {
            return;
        }
        pendingTrimPadIds.clear();
        openTrimmerById(pad.getId());
    }

    private void openNextPendingTrimmer() {
        Long nextId = pendingTrimPadIds.pollFirst();
        if (nextId != null) {
            openTrimmerById(nextId);
        }
    }

    private void openTrimmerById(long padId) {
        playerManager.stop();
        Intent intent = new Intent(this, TrimAudioActivity.class);
        intent.putExtra(TrimAudioActivity.EXTRA_PAD_ID, padId);
        trimAudioLauncher.launch(intent);
    }

    @Override
    public void onStateChanged(long activePadId, PlaybackState state, int positionMs, int durationMs) {
        adapter.updatePlaybackState(activePadId, state, positionMs, durationMs);
        updateDeckUI(activePadId, state, positionMs, durationMs);
    }

    @Override
    public void onProgressUpdated(long activePadId, int positionMs, int durationMs) {
        adapter.updatePlaybackProgress(activePadId, positionMs, durationMs);
        if (!userSeekingDeck && nowPlayingDeck.getVisibility() == View.VISIBLE) {
            updateDeckProgress(positionMs, durationMs);
        }
    }

    @Override
    public void onPlaybackError(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void updateDeckUI(long activePadId, PlaybackState state, int positionMs, int durationMs) {
        if (activePadId == -1L || state == PlaybackState.IDLE) {
            nowPlayingDeck.setVisibility(View.GONE);
            return;
        }

        SoundPad activePad = adapter.findPadById(activePadId);
        if (activePad == null) {
            nowPlayingDeck.setVisibility(View.GONE);
            return;
        }

        nowPlayingDeck.setVisibility(View.VISIBLE);
        textDeckTitle.setText(activePad.getTitle());

        int padColor = activePad.getColorHex();
        int amberColor = ContextCompat.getColor(this, R.color.accent_amber);
        int dotColor = (state == PlaybackState.PLAYING) ? padColor : amberColor;

        GradientDrawable dotDrawable = new GradientDrawable();
        dotDrawable.setShape(GradientDrawable.OVAL);
        dotDrawable.setColor(dotColor);
        deckColorDot.setBackground(dotDrawable);

        if (state == PlaybackState.PLAYING) {
            textDeckStatus.setText(R.string.status_playing);
            textDeckStatus.setTextColor(padColor);
            textDeckStatus.setBackgroundTintList(ColorStateList.valueOf(ColorUtils.setAlphaComponent(padColor, 48)));
            btnDeckPlayPause.setIconResource(R.drawable.ic_pause);
            btnDeckPlayPause.setBackgroundTintList(ColorStateList.valueOf(padColor));
            seekDeckProgress.setProgressTintList(ColorStateList.valueOf(padColor));
            seekDeckProgress.setThumbTintList(ColorStateList.valueOf(padColor));
        } else {
            textDeckStatus.setText(R.string.status_paused);
            textDeckStatus.setTextColor(amberColor);
            textDeckStatus.setBackgroundTintList(ColorStateList.valueOf(ColorUtils.setAlphaComponent(amberColor, 48)));
            btnDeckPlayPause.setIconResource(R.drawable.ic_play);
            btnDeckPlayPause.setBackgroundTintList(ColorStateList.valueOf(amberColor));
            seekDeckProgress.setProgressTintList(ColorStateList.valueOf(amberColor));
            seekDeckProgress.setThumbTintList(ColorStateList.valueOf(amberColor));
        }

        updateDeckProgress(positionMs, durationMs);
    }

    private void updateDeckProgress(int positionMs, int durationMs) {
        if (durationMs > 0) {
            int progress = (int) Math.min(1000L, Math.max(0L, (positionMs * 1000L) / durationMs));
            seekDeckProgress.setProgress(progress);
            textDeckTime.setText(TimeFormatter.formatDuration(positionMs) + " / " + TimeFormatter.formatDuration(durationMs));
        } else {
            seekDeckProgress.setProgress(0);
            textDeckTime.setText(TimeFormatter.formatDuration(positionMs));
        }
    }

    private void showEditPadDialog(SoundPad pad) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_edit_pad, null);
        TextInputLayout inputLayoutName = dialogView.findViewById(R.id.inputLayoutPadName);
        TextInputEditText editName = dialogView.findViewById(R.id.editPadName);
        TextView textLinkedFile = dialogView.findViewById(R.id.textLinkedFile);
        TextView textTrimRange = dialogView.findViewById(R.id.textTrimRange);
        MaterialButton btnOpenTrimmer = dialogView.findViewById(R.id.btnOpenTrimmer);
        LinearLayout colorPalette = dialogView.findViewById(R.id.colorPaletteContainer);
        TextView textVolumeLabel = dialogView.findViewById(R.id.textVolumeLabel);
        SeekBar seekVolume = dialogView.findViewById(R.id.seekPadVolume);
        MaterialSwitch switchLoop = dialogView.findViewById(R.id.switchPadLoop);
        MaterialButton btnReplaceAudio = dialogView.findViewById(R.id.btnReplaceAudio);
        MaterialButton btnDeletePad = dialogView.findViewById(R.id.btnDeletePad);

        editName.setText(pad.getTitle());
        String fileName = (pad.getOriginalFileName() != null && !pad.getOriginalFileName().isEmpty())
                ? pad.getOriginalFileName()
                : "áudio local";
        textLinkedFile.setText(getString(R.string.label_linked_file, fileName));
        textTrimRange.setText(getString(
                R.string.label_trim_range,
                TimeFormatter.formatPreciseDuration(pad.getEffectiveStartMs()),
                TimeFormatter.formatPreciseDuration(pad.getEffectiveEndMs()),
                TimeFormatter.formatPreciseDuration(pad.getEffectiveDurationMs())
        ));

        final int[] selectedColor = new int[]{pad.getColorHex()};
        buildColorSwatches(colorPalette, selectedColor);

        int initialVolPercent = Math.round(SoundPad.clampVolume(pad.getVolume()) * 100f);
        seekVolume.setProgress(initialVolPercent);
        textVolumeLabel.setText(getString(R.string.label_pad_volume, initialVolPercent));
        seekVolume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                textVolumeLabel.setText(getString(R.string.label_pad_volume, progress));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        switchLoop.setChecked(pad.isLoop());

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.edit_pad_title)
                .setView(dialogView)
                .setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.btn_save, null)
                .create();

        btnOpenTrimmer.setOnClickListener(v -> {
            dialog.dismiss();
            openTrimmer(pad);
        });

        btnReplaceAudio.setOnClickListener(v -> {
            dialog.dismiss();
            padPendingReplacement = pad;
            replaceAudioLauncher.launch(AUDIO_MIME_TYPES);
        });

        btnDeletePad.setOnClickListener(v -> {
            dialog.dismiss();
            confirmDeletePad(pad);
        });

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String newName = (editName.getText() != null) ? editName.getText().toString().trim() : "";
            if (newName.isEmpty()) {
                inputLayoutName.setError(getString(R.string.error_empty_name));
                return;
            }
            inputLayoutName.setError(null);

            pad.setTitle(newName);
            pad.setColorHex(selectedColor[0]);
            pad.setVolume(seekVolume.getProgress() / 100f);
            pad.setLoop(switchLoop.isChecked());

            ioExecutor.execute(() -> {
                dbHelper.updatePad(pad);
                List<SoundPad> updated = dbHelper.getAllPads();
                runOnUiThread(() -> {
                    currentPads.clear();
                    currentPads.addAll(updated);
                    adapter.setPads(currentPads);
                    playerManager.updateActivePadSettings(pad);
                    updateDeckUI(playerManager.getActivePadId(), playerManager.getState(),
                            playerManager.getLastPositionMs(), playerManager.getLastDurationMs());
                    Toast.makeText(this, R.string.pad_saved, Toast.LENGTH_SHORT).show();
                });
            });
            dialog.dismiss();
        }));

        currentEditDialog = dialog;
        dialog.show();
    }

    private void buildColorSwatches(LinearLayout container, int[] selectedColor) {
        float density = getResources().getDisplayMetrics().density;
        int sizePx = Math.round(36 * density);
        int marginPx = Math.round(8 * density);
        List<View> swatchViews = new ArrayList<>();

        for (int color : SoundPad.PAD_COLORS) {
            View swatch = new View(this);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(sizePx, sizePx);
            params.setMarginEnd(marginPx);
            params.gravity = Gravity.CENTER_VERTICAL;
            swatch.setLayoutParams(params);
            swatch.setTag(color);
            swatch.setOnClickListener(v -> {
                selectedColor[0] = color;
                refreshSwatchBorders(swatchViews, selectedColor[0], density);
            });
            swatchViews.add(swatch);
            container.addView(swatch);
        }
        refreshSwatchBorders(swatchViews, selectedColor[0], density);
    }

    private void refreshSwatchBorders(List<View> swatchViews, int selectedColor, float density) {
        int selectedStroke = Math.round(3 * density);
        int normalStroke = Math.round(1 * density);
        for (View view : swatchViews) {
            int color = (int) view.getTag();
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(color);
            if (color == selectedColor) {
                bg.setStroke(selectedStroke, Color.WHITE);
            } else {
                bg.setStroke(normalStroke, Color.parseColor("#475569"));
            }
            view.setBackground(bg);
        }
    }

    private void confirmDeletePad(SoundPad pad) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.confirm_delete_title)
                .setMessage(getString(R.string.confirm_delete_message, pad.getTitle()))
                .setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.btn_delete_pad, (d, which) -> deletePad(pad))
                .show();
    }

    private void deletePad(SoundPad pad) {
        if (playerManager.getActivePadId() == pad.getId()) {
            playerManager.stop();
        }
        ioExecutor.execute(() -> {
            dbHelper.deletePad(pad.getId());
            storageManager.deleteLocalFile(pad.getFilePath());
            List<SoundPad> updated = dbHelper.getAllPads();
            runOnUiThread(() -> {
                currentPads.clear();
                currentPads.addAll(updated);
                adapter.setPads(currentPads);
                updateEmptyAndHeaderState();
                Toast.makeText(this, R.string.pad_deleted, Toast.LENGTH_SHORT).show();
            });
        });
    }
}
