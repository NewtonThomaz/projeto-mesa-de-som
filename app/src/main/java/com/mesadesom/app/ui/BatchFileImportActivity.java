package com.mesadesom.app.ui;

import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.mesadesom.app.R;
import com.mesadesom.app.data.AudioStorageManager;
import com.mesadesom.app.data.PadDatabaseHelper;
import com.mesadesom.app.model.SoundPad;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BatchFileImportActivity extends AppCompatActivity {
    public static final String EXTRA_AUTO_OPEN_PICKER = "extra_auto_open_picker";
    public static final String EXTRA_ADDED_PAD_IDS = "extra_added_pad_ids";
    private static final String[] AUDIO_MIME_TYPES = new String[]{"audio/*"};

    private MaterialToolbar toolbar;
    private TextInputEditText editBatchCategory;
    private LinearLayout categoryPresetContainer;
    private MaterialButton btnAddMoreFiles;
    private LinearLayout progressContainer;
    private TextView textProgressStatus;
    private LinearProgressIndicator progressBar;
    private RecyclerView recyclerFiles;
    private LinearLayout emptyState;
    private MaterialButton btnSaveAll;

    private AudioStorageManager storageManager;
    private PadDatabaseHelper dbHelper;
    private BatchFileAdapter adapter;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();

    private final List<BatchFileAdapter.QueuedAudioFile> queuedFiles = new ArrayList<>();
    private final Set<String> seenUriKeys = new LinkedHashSet<>();
    private boolean isImporting = false;

    private final ActivityResultLauncher<String[]> pickMoreFilesLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
                if (uris != null && !uris.isEmpty()) {
                    resolveAndAppendUris(uris);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_batch_file_import);

        storageManager = new AudioStorageManager(this);
        dbHelper = new PadDatabaseHelper(this);

        applyEdgeToEdgeInsets();
        bindViews();
        setupToolbar();
        setupCategoryPresets();
        setupList();
        setupButtons();

        List<Uri> initialUris = extractInitialUris(getIntent());
        if (!initialUris.isEmpty()) {
            resolveAndAppendUris(initialUris);
        } else {
            syncQueueUI();
            if (getIntent().getBooleanExtra(EXTRA_AUTO_OPEN_PICKER, false)) {
                pickMoreFilesLauncher.launch(AUDIO_MIME_TYPES);
            }
        }
    }

    private void applyEdgeToEdgeInsets() {
        View root = findViewById(R.id.batchImportRoot);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private void bindViews() {
        toolbar = findViewById(R.id.toolbarBatchImport);
        editBatchCategory = findViewById(R.id.editBatchCategory);
        categoryPresetContainer = findViewById(R.id.batchCategoryPresetContainer);
        btnAddMoreFiles = findViewById(R.id.btnBatchAddMoreFiles);
        progressContainer = findViewById(R.id.batchProgressContainer);
        textProgressStatus = findViewById(R.id.textBatchProgressStatus);
        progressBar = findViewById(R.id.batchProgressBar);
        recyclerFiles = findViewById(R.id.recyclerBatchFiles);
        emptyState = findViewById(R.id.batchEmptyState);
        btnSaveAll = findViewById(R.id.btnBatchSaveAll);
    }

    private void setupToolbar() {
        toolbar.setNavigationOnClickListener(v -> {
            if (!isImporting) {
                finish();
            }
        });
    }

    private void setupCategoryPresets() {
        editBatchCategory.setText(SoundPad.DEFAULT_CATEGORY);
        String[] presets = new String[]{
                SoundPad.DEFAULT_CATEGORY,
                SoundPad.CATEGORY_CORNETA,
                SoundPad.CATEGORY_CANCOES
        };
        float density = getResources().getDisplayMetrics().density;
        int marginPx = Math.round(6 * density);

        for (String preset : presets) {
            Chip chip = new Chip(this);
            chip.setText(preset);
            chip.setChipBackgroundColorResource(R.color.bg_surface);
            chip.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            chip.setChipStrokeColorResource(R.color.stroke_subtle);
            chip.setChipStrokeWidth(density);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            params.setMarginEnd(marginPx);
            chip.setLayoutParams(params);
            chip.setOnClickListener(v -> editBatchCategory.setText(preset));
            categoryPresetContainer.addView(chip);
        }
    }

    private void setupList() {
        adapter = new BatchFileAdapter(position -> {
            if (isImporting || position < 0 || position >= queuedFiles.size()) {
                return;
            }
            BatchFileAdapter.QueuedAudioFile removed = queuedFiles.remove(position);
            seenUriKeys.remove(removed.uri.toString());
            syncQueueUI();
        });
        recyclerFiles.setLayoutManager(new LinearLayoutManager(this));
        recyclerFiles.setAdapter(adapter);
    }

    private void setupButtons() {
        btnAddMoreFiles.setOnClickListener(v -> {
            if (!isImporting) {
                pickMoreFilesLauncher.launch(AUDIO_MIME_TYPES);
            }
        });

        btnSaveAll.setOnClickListener(v -> {
            if (!isImporting && !queuedFiles.isEmpty()) {
                importQueuedFiles();
            }
        });
    }

    private List<Uri> extractInitialUris(Intent intent) {
        List<Uri> uris = new ArrayList<>();
        if (intent == null) {
            return uris;
        }
        ClipData clipData = intent.getClipData();
        if (clipData != null) {
            for (int i = 0; i < clipData.getItemCount(); i++) {
                Uri uri = clipData.getItemAt(i).getUri();
                if (uri != null) {
                    uris.add(uri);
                }
            }
        } else if (intent.getData() != null) {
            uris.add(intent.getData());
        }
        return uris;
    }

    private void resolveAndAppendUris(List<Uri> uris) {
        ioExecutor.execute(() -> {
            List<BatchFileAdapter.QueuedAudioFile> resolved = new ArrayList<>();
            ContentResolver resolver = getContentResolver();

            for (Uri uri : uris) {
                if (uri == null) {
                    continue;
                }
                String key = uri.toString();
                if (seenUriKeys.contains(key)) {
                    continue;
                }
                seenUriKeys.add(key);
                String fileName = queryDisplayName(resolver, uri);
                String title = buildCleanTitle(fileName);
                resolved.add(new BatchFileAdapter.QueuedAudioFile(uri, title, fileName));
            }

            runOnUiThread(() -> {
                queuedFiles.addAll(resolved);
                syncQueueUI();
            });
        });
    }

    private void syncQueueUI() {
        int count = queuedFiles.size();
        adapter.setItems(queuedFiles);
        if (count == 0) {
            toolbar.setSubtitle(R.string.batch_import_subtitle_empty);
            recyclerFiles.setVisibility(View.GONE);
            emptyState.setVisibility(View.VISIBLE);
            btnSaveAll.setText(R.string.batch_import_save_zero);
            btnSaveAll.setEnabled(false);
        } else {
            emptyState.setVisibility(View.GONE);
            recyclerFiles.setVisibility(View.VISIBLE);
            if (count == 1) {
                toolbar.setSubtitle(R.string.batch_import_subtitle_one);
                btnSaveAll.setText(R.string.batch_import_save_one);
            } else {
                toolbar.setSubtitle(getString(R.string.batch_import_subtitle_many, count));
                btnSaveAll.setText(getString(R.string.batch_import_save_many, count));
            }
            btnSaveAll.setEnabled(!isImporting);
        }
    }

    private void importQueuedFiles() {
        isImporting = true;
        btnAddMoreFiles.setEnabled(false);
        btnSaveAll.setEnabled(false);
        adapter.setRemovingEnabled(false);

        final List<BatchFileAdapter.QueuedAudioFile> batch = new ArrayList<>(queuedFiles);
        final int total = batch.size();
        final String rawCategory = (editBatchCategory.getText() != null)
                ? editBatchCategory.getText().toString().trim()
                : "";
        final String category = SoundPad.sanitizeCategory(rawCategory);

        progressContainer.setVisibility(View.VISIBLE);
        progressBar.setIndeterminate(false);
        progressBar.setMax(total);
        progressBar.setProgress(0);
        textProgressStatus.setText(getString(R.string.importing_progress, 1, total));

        ioExecutor.execute(() -> {
            int baseOrder = dbHelper.getAllPads().size();
            long now = System.currentTimeMillis();
            List<SoundPad> toInsert = new ArrayList<>();
            int failCount = 0;

            for (int i = 0; i < total; i++) {
                final int step = i + 1;
                runOnUiThread(() -> textProgressStatus.setText(getString(R.string.importing_progress, step, total)));
                BatchFileAdapter.QueuedAudioFile item = batch.get(i);
                try {
                    AudioStorageManager.ImportedAudio imported = storageManager.importAudioFromUri(item.uri);
                    SoundPad pad = new SoundPad();
                    pad.setTitle(imported.title);
                    pad.setFilePath(imported.filePath);
                    pad.setOriginalFileName(imported.originalFileName);
                    pad.setDurationMs(imported.durationMs);
                    pad.setCategory(category);
                    pad.setColorHex(pickColorForCategory(category, baseOrder + toInsert.size()));
                    pad.setVolume(1.0f);
                    pad.setLoop(false);
                    pad.setSortOrder(baseOrder + toInsert.size());
                    pad.setCreatedAt(now + i);
                    pad.setTrimStartMs(0L);
                    pad.setTrimEndMs(0L);
                    toInsert.add(pad);
                } catch (IOException | RuntimeException e) {
                    failCount++;
                }
                final int done = i + 1;
                runOnUiThread(() -> progressBar.setProgress(done));
            }

            List<Long> insertedIds = dbHelper.insertPads(toInsert);
            final int finalFail = failCount;

            runOnUiThread(() -> {
                isImporting = false;
                progressContainer.setVisibility(View.GONE);
                if (insertedIds.isEmpty()) {
                    btnAddMoreFiles.setEnabled(true);
                    adapter.setRemovingEnabled(true);
                    syncQueueUI();
                    Toast.makeText(this, R.string.import_error_single, Toast.LENGTH_LONG).show();
                    return;
                }
                if (finalFail > 0) {
                    Toast.makeText(this, getString(R.string.import_error_partial, insertedIds.size(), finalFail), Toast.LENGTH_LONG).show();
                }

                long[] idsArray = new long[insertedIds.size()];
                for (int i = 0; i < insertedIds.size(); i++) {
                    idsArray[i] = insertedIds.get(i);
                }

                Intent result = new Intent();
                result.putExtra(EXTRA_ADDED_PAD_IDS, idsArray);
                setResult(RESULT_OK, result);
                finish();
            });
        });
    }

    private int pickColorForCategory(String category, int index) {
        if (SoundPad.CATEGORY_CORNETA.equals(category)) {
            return (index % 2 == 0) ? 0xFFF59E0B : 0xFFF97316;
        }
        if (SoundPad.CATEGORY_CANCOES.equals(category)) {
            int[] palette = new int[]{0xFF10B981, 0xFF06B6D4, 0xFF3B82F6, 0xFF8B5CF6};
            return palette[Math.abs(index) % palette.length];
        }
        return SoundPad.colorForIndex(index);
    }

    private String queryDisplayName(ContentResolver resolver, Uri uri) {
        String name = null;
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    name = cursor.getString(idx);
                }
            }
        } catch (RuntimeException ignored) {
            // Usa fallback abaixo.
        }
        if (name == null || name.trim().isEmpty()) {
            String segment = uri.getLastPathSegment();
            name = (segment != null && !segment.trim().isEmpty()) ? segment : "audio_" + System.currentTimeMillis();
        }
        return name.trim();
    }

    private String buildCleanTitle(String displayName) {
        String clean = displayName;
        int dotIndex = clean.lastIndexOf('.');
        if (dotIndex > 0) {
            clean = clean.substring(0, dotIndex);
        }
        clean = clean.replace('_', ' ').replaceAll("\\s+", " ").trim();
        return clean.isEmpty() ? "Novo Som" : clean;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ioExecutor.shutdown();
    }
}
