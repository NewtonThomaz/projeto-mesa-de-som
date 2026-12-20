package com.mesadesom.app.ui;

import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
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
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.mesadesom.app.R;
import com.mesadesom.app.data.AcervoManager;
import com.mesadesom.app.data.AudioStorageManager;
import com.mesadesom.app.data.PadDatabaseHelper;
import com.mesadesom.app.model.SoundPad;
import com.mesadesom.app.util.TextSearchNormalizer;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AcervoActivity extends AppCompatActivity implements AcervoAdapter.OnAcervoInteractionListener {
    public static final String EXTRA_ADDED_PAD_ID = "extra_added_pad_id";
    public static final String EXTRA_OPEN_FILE_MANAGER = "extra_open_file_manager";
    private static final String FILTER_ALL = "__ALL__";

    private MaterialToolbar toolbarAcervo;
    private TextInputLayout searchAcervoLayout;
    private TextInputEditText editAcervoSearch;
    private View acervoFilterScroll;
    private ChipGroup chipGroupAcervo;
    private LinearProgressIndicator acervoCopyProgress;
    private RecyclerView recyclerAcervo;
    private LinearLayout acervoEmptyState;
    private TextView textAcervoEmptyTitle;
    private TextView textAcervoEmptyDesc;
    private MaterialButton btnAcervoOpenFiles;

    private AcervoManager acervoManager;
    private PadDatabaseHelper dbHelper;
    private AcervoAdapter adapter;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();

    private List<AcervoManager.AcervoItem> allItems = new ArrayList<>();
    private String selectedCategory = FILTER_ALL;
    private String currentQuery = "";
    private boolean isCopying = false;

    private MediaPlayer previewPlayer;
    private String previewingId = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_acervo);

        acervoManager = new AcervoManager(this);
        dbHelper = new PadDatabaseHelper(this);

        applyEdgeToEdgeInsets();
        bindViews();
        setupToolbar();
        setupList();
        setupSearch();
        loadData();
    }

    private void applyEdgeToEdgeInsets() {
        View root = findViewById(R.id.acervoRoot);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private void bindViews() {
        toolbarAcervo = findViewById(R.id.toolbarAcervo);
        searchAcervoLayout = findViewById(R.id.searchAcervoLayout);
        editAcervoSearch = findViewById(R.id.editAcervoSearch);
        acervoFilterScroll = findViewById(R.id.acervoFilterScroll);
        chipGroupAcervo = findViewById(R.id.chipGroupAcervo);
        acervoCopyProgress = findViewById(R.id.acervoCopyProgress);
        recyclerAcervo = findViewById(R.id.recyclerAcervo);
        acervoEmptyState = findViewById(R.id.acervoEmptyState);
        textAcervoEmptyTitle = findViewById(R.id.textAcervoEmptyTitle);
        textAcervoEmptyDesc = findViewById(R.id.textAcervoEmptyDesc);
        btnAcervoOpenFiles = findViewById(R.id.btnAcervoOpenFiles);
    }

    private void setupToolbar() {
        toolbarAcervo.setNavigationOnClickListener(v -> finish());
        btnAcervoOpenFiles.setOnClickListener(v -> {
            stopPreview();
            Intent data = new Intent();
            data.putExtra(EXTRA_OPEN_FILE_MANAGER, true);
            setResult(RESULT_OK, data);
            finish();
        });
    }

    private void setupList() {
        adapter = new AcervoAdapter(this);
        recyclerAcervo.setLayoutManager(new LinearLayoutManager(this));
        recyclerAcervo.setAdapter(adapter);
    }

    private void setupSearch() {
        editAcervoSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentQuery = (s != null) ? s.toString() : "";
                applyFilters();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    private void loadData() {
        ioExecutor.execute(() -> {
            List<AcervoManager.AcervoItem> catalog = acervoManager.loadCatalog();
            List<SoundPad> existingPads = dbHelper.getAllPads();
            Set<String> normalizedTitles = new HashSet<>();
            for (SoundPad pad : existingPads) {
                normalizedTitles.add(TextSearchNormalizer.normalize(pad.getTitle()));
            }

            runOnUiThread(() -> {
                allItems = catalog;
                adapter.setExistingTitles(normalizedTitles);

                if (allItems.isEmpty()) {
                    toolbarAcervo.setSubtitle(R.string.acervo_subtitle_empty);
                    searchAcervoLayout.setVisibility(View.GONE);
                    acervoFilterScroll.setVisibility(View.GONE);
                    recyclerAcervo.setVisibility(View.GONE);
                    acervoEmptyState.setVisibility(View.VISIBLE);
                    textAcervoEmptyTitle.setText(R.string.acervo_empty_title);
                    textAcervoEmptyDesc.setText(R.string.acervo_empty_desc);
                    btnAcervoOpenFiles.setVisibility(View.VISIBLE);
                } else {
                    toolbarAcervo.setSubtitle(getString(R.string.acervo_subtitle_count, allItems.size()));
                    searchAcervoLayout.setVisibility(View.VISIBLE);
                    acervoFilterScroll.setVisibility(View.VISIBLE);
                    buildCategoryChips();
                    applyFilters();
                }
            });
        });
    }

    private void buildCategoryChips() {
        chipGroupAcervo.removeAllViews();
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (AcervoManager.AcervoItem item : allItems) {
            Integer prev = counts.get(item.category);
            counts.put(item.category, prev == null ? 1 : prev + 1);
        }

        int allId = View.generateViewId();
        Chip allChip = createFilterChip(allId, getString(R.string.filter_all_count, allItems.size()), FILTER_ALL);
        allChip.setChecked(true);
        chipGroupAcervo.addView(allChip);

        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            String label = entry.getKey() + " (" + entry.getValue() + ")";
            Chip chip = createFilterChip(View.generateViewId(), label, entry.getKey());
            chipGroupAcervo.addView(chip);
        }

        chipGroupAcervo.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                return;
            }
            Chip checked = group.findViewById(checkedIds.get(0));
            if (checked != null && checked.getTag() instanceof String) {
                selectedCategory = (String) checked.getTag();
                applyFilters();
            }
        });
    }

    private Chip createFilterChip(int id, String text, String categoryTag) {
        Chip chip = new Chip(this);
        chip.setId(id);
        chip.setText(text);
        chip.setTag(categoryTag);
        chip.setCheckable(true);
        chip.setClickable(true);
        chip.setChipBackgroundColorResource(R.color.bg_surface);
        chip.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        chip.setChipStrokeColorResource(R.color.stroke_subtle);
        chip.setChipStrokeWidth(getResources().getDisplayMetrics().density);
        return chip;
    }

    private void applyFilters() {
        if (allItems.isEmpty()) {
            return;
        }
        List<AcervoManager.AcervoItem> filtered = new ArrayList<>();
        for (AcervoManager.AcervoItem item : allItems) {
            boolean matchesCategory = FILTER_ALL.equals(selectedCategory) || selectedCategory.equals(item.category);
            boolean matchesQuery = TextSearchNormalizer.matches(currentQuery, item.title, item.category);
            if (matchesCategory && matchesQuery) {
                filtered.add(item);
            }
        }
        adapter.setItems(filtered);
        if (filtered.isEmpty()) {
            recyclerAcervo.setVisibility(View.GONE);
            acervoEmptyState.setVisibility(View.VISIBLE);
            textAcervoEmptyTitle.setText(R.string.acervo_no_results_title);
            textAcervoEmptyDesc.setText(R.string.acervo_no_results_desc);
            btnAcervoOpenFiles.setVisibility(View.GONE);
        } else {
            acervoEmptyState.setVisibility(View.GONE);
            recyclerAcervo.setVisibility(View.VISIBLE);
        }
    }

    @Override
    public void onPreviewClick(AcervoManager.AcervoItem item) {
        if (item == null) {
            return;
        }
        if (item.id.equals(previewingId)) {
            stopPreview();
            return;
        }
        startPreview(item);
    }

    @Override
    public void onUseItemClick(AcervoManager.AcervoItem item) {
        if (item == null || isCopying) {
            return;
        }
        stopPreview();
        isCopying = true;
        acervoCopyProgress.setVisibility(View.VISIBLE);

        ioExecutor.execute(() -> {
            try {
                AudioStorageManager.ImportedAudio imported = acervoManager.copyAcervoItemToOfflineStorage(item);
                List<SoundPad> existing = dbHelper.getAllPads();

                SoundPad pad = new SoundPad();
                pad.setTitle(imported.title);
                pad.setFilePath(imported.filePath);
                pad.setOriginalFileName(imported.originalFileName);
                pad.setDurationMs(imported.durationMs);
                pad.setCategory(item.category);
                pad.setColorHex(pickColorForCategory(item.category, existing.size()));
                pad.setVolume(1.0f);
                pad.setLoop(false);
                pad.setSortOrder(existing.size());
                pad.setCreatedAt(System.currentTimeMillis());
                pad.setTrimStartMs(0L);
                pad.setTrimEndMs(0L);

                long newId = dbHelper.insertPad(pad);
                if (newId <= 0L) {
                    throw new IOException("Falha ao salvar o botão no banco local.");
                }

                runOnUiThread(() -> {
                    isCopying = false;
                    acervoCopyProgress.setVisibility(View.GONE);
                    Intent result = new Intent();
                    result.putExtra(EXTRA_ADDED_PAD_ID, newId);
                    setResult(RESULT_OK, result);
                    finish();
                });
            } catch (IOException | RuntimeException e) {
                runOnUiThread(() -> {
                    isCopying = false;
                    acervoCopyProgress.setVisibility(View.GONE);
                    Toast.makeText(this, R.string.import_error_single, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private int pickColorForCategory(String category, int index) {
        if (SoundPad.CATEGORY_CORNETA.equals(category)) {
            return (index % 2 == 0) ? 0xFFF59E0B : 0xFFF97316; // Âmbar / Laranja
        }
        if (SoundPad.CATEGORY_CANCOES.equals(category)) {
            int[] palette = new int[]{0xFF10B981, 0xFF06B6D4, 0xFF3B82F6, 0xFF8B5CF6};
            return palette[Math.abs(index) % palette.length];
        }
        return SoundPad.colorForIndex(index);
    }

    private void startPreview(AcervoManager.AcervoItem item) {
        stopPreview();
        MediaPlayer mp = new MediaPlayer();
        try (AssetFileDescriptor afd = getAssets().openFd(item.assetPath)) {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build();
            mp.setAudioAttributes(attrs);
            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            mp.setOnCompletionListener(player -> stopPreview());
            mp.setOnErrorListener((player, what, extra) -> {
                stopPreview();
                Toast.makeText(this, R.string.acervo_preview_error, Toast.LENGTH_SHORT).show();
                return true;
            });
            mp.prepare();
            mp.start();
            previewPlayer = mp;
            previewingId = item.id;
            adapter.setPreviewingId(previewingId);
        } catch (IOException | IllegalStateException e) {
            mp.release();
            Toast.makeText(this, R.string.acervo_preview_error, Toast.LENGTH_SHORT).show();
        }
    }

    private void stopPreview() {
        previewingId = null;
        if (adapter != null) {
            adapter.setPreviewingId(null);
        }
        if (previewPlayer != null) {
            try {
                if (previewPlayer.isPlaying()) {
                    previewPlayer.stop();
                }
            } catch (IllegalStateException ignored) {
                // Já parado.
            }
            previewPlayer.release();
            previewPlayer = null;
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        stopPreview();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopPreview();
        ioExecutor.shutdown();
    }
}
