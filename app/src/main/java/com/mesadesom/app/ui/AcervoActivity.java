package com.mesadesom.app.ui;

import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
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
import com.mesadesom.app.util.PadSelectionHelper;
import com.mesadesom.app.util.TextSearchNormalizer;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AcervoActivity extends AppCompatActivity implements AcervoAdapter.OnAcervoInteractionListener {
    public static final String EXTRA_ADDED_PAD_ID = "extra_added_pad_id";
    public static final String EXTRA_ADDED_PAD_IDS = "extra_added_pad_ids";
    public static final String EXTRA_OPEN_FILE_MANAGER = "extra_open_file_manager";
    private static final String FILTER_ALL = "__ALL__";

    private View acervoNormalHeader;
    private MaterialToolbar toolbarAcervo;
    private MaterialButton btnAcervoStartSelection;
    private LinearLayout acervoSelectionBar;
    private ImageButton btnAcervoExitSelection;
    private TextView textAcervoSelectionCount;
    private MaterialButton btnAcervoSelectAll;
    private TextInputLayout searchAcervoLayout;
    private TextInputEditText editAcervoSearch;
    private View acervoFilterScroll;
    private ChipGroup chipGroupAcervo;
    private LinearLayout acervoCopyProgressContainer;
    private TextView textAcervoCopyStatus;
    private LinearProgressIndicator acervoCopyProgress;
    private RecyclerView recyclerAcervo;
    private LinearLayout acervoEmptyState;
    private TextView textAcervoEmptyTitle;
    private TextView textAcervoEmptyDesc;
    private MaterialButton btnAcervoOpenFiles;
    private LinearLayout acervoBatchFooter;
    private MaterialButton btnAcervoConfirmBatch;

    private AcervoManager acervoManager;
    private PadDatabaseHelper dbHelper;
    private AcervoAdapter adapter;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();

    private List<AcervoManager.AcervoItem> allItems = new ArrayList<>();
    private final List<AcervoManager.AcervoItem> visibleItems = new ArrayList<>();
    private final Set<String> selectedItemIds = new LinkedHashSet<>();
    private OnBackPressedCallback selectionBackCallback;
    private String selectedCategory = FILTER_ALL;
    private String currentQuery = "";
    private boolean isSelectionMode = false;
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
        setupSelectionMode();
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
        acervoNormalHeader = findViewById(R.id.acervoNormalHeader);
        toolbarAcervo = findViewById(R.id.toolbarAcervo);
        btnAcervoStartSelection = findViewById(R.id.btnAcervoStartSelection);
        acervoSelectionBar = findViewById(R.id.acervoSelectionBar);
        btnAcervoExitSelection = findViewById(R.id.btnAcervoExitSelection);
        textAcervoSelectionCount = findViewById(R.id.textAcervoSelectionCount);
        btnAcervoSelectAll = findViewById(R.id.btnAcervoSelectAll);
        searchAcervoLayout = findViewById(R.id.searchAcervoLayout);
        editAcervoSearch = findViewById(R.id.editAcervoSearch);
        acervoFilterScroll = findViewById(R.id.acervoFilterScroll);
        chipGroupAcervo = findViewById(R.id.chipGroupAcervo);
        acervoCopyProgressContainer = findViewById(R.id.acervoCopyProgressContainer);
        textAcervoCopyStatus = findViewById(R.id.textAcervoCopyStatus);
        acervoCopyProgress = findViewById(R.id.acervoCopyProgress);
        recyclerAcervo = findViewById(R.id.recyclerAcervo);
        acervoEmptyState = findViewById(R.id.acervoEmptyState);
        textAcervoEmptyTitle = findViewById(R.id.textAcervoEmptyTitle);
        textAcervoEmptyDesc = findViewById(R.id.textAcervoEmptyDesc);
        btnAcervoOpenFiles = findViewById(R.id.btnAcervoOpenFiles);
        acervoBatchFooter = findViewById(R.id.acervoBatchFooter);
        btnAcervoConfirmBatch = findViewById(R.id.btnAcervoConfirmBatch);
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

    private void setupSelectionMode() {
        selectionBackCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                if (!isCopying) {
                    exitSelectionMode();
                }
            }
        };
        getOnBackPressedDispatcher().addCallback(this, selectionBackCallback);

        btnAcervoStartSelection.setOnClickListener(v -> {
            if (!isCopying && !allItems.isEmpty()) {
                isSelectionMode = true;
                selectedItemIds.clear();
                syncSelectionUI();
            }
        });

        btnAcervoExitSelection.setOnClickListener(v -> {
            if (!isCopying) {
                exitSelectionMode();
            }
        });

        btnAcervoSelectAll.setOnClickListener(v -> {
            if (isCopying) {
                return;
            }
            List<String> visibleIds = collectVisibleIds();
            PadSelectionHelper.toggleSelectAllVisible(selectedItemIds, visibleIds);
            syncSelectionUI();
        });

        btnAcervoConfirmBatch.setOnClickListener(v -> {
            if (!isCopying && !selectedItemIds.isEmpty()) {
                addSelectedItemsBatch();
            }
        });
    }

    private List<String> collectVisibleIds() {
        List<String> ids = new ArrayList<>(visibleItems.size());
        for (AcervoManager.AcervoItem item : visibleItems) {
            ids.add(item.id);
        }
        return ids;
    }

    private void enterSelectionMode(String initialId) {
        isSelectionMode = true;
        selectedItemIds.clear();
        if (initialId != null) {
            selectedItemIds.add(initialId);
        }
        syncSelectionUI();
    }

    private void exitSelectionMode() {
        isSelectionMode = false;
        selectedItemIds.clear();
        syncSelectionUI();
    }

    private void toggleSelection(String id) {
        PadSelectionHelper.toggle(selectedItemIds, id);
        if (selectedItemIds.isEmpty()) {
            exitSelectionMode();
        } else {
            syncSelectionUI();
        }
    }

    private void syncSelectionUI() {
        if (selectionBackCallback != null) {
            selectionBackCallback.setEnabled(isSelectionMode);
        }

        if (isSelectionMode) {
            acervoNormalHeader.setVisibility(View.GONE);
            acervoSelectionBar.setVisibility(View.VISIBLE);
            acervoBatchFooter.setVisibility(View.VISIBLE);

            int count = selectedItemIds.size();
            if (count == 0) {
                textAcervoSelectionCount.setText(R.string.selection_count_zero);
                btnAcervoConfirmBatch.setText(R.string.acervo_batch_add_one);
            } else if (count == 1) {
                textAcervoSelectionCount.setText(getString(R.string.selection_count_one, count));
                btnAcervoConfirmBatch.setText(R.string.acervo_batch_add_one);
            } else {
                textAcervoSelectionCount.setText(getString(R.string.selection_count_many, count));
                btnAcervoConfirmBatch.setText(getString(R.string.acervo_batch_add_many, count));
            }
            btnAcervoConfirmBatch.setEnabled(count > 0 && !isCopying);

            List<String> visibleIds = collectVisibleIds();
            boolean allSelected = PadSelectionHelper.areAllSelected(selectedItemIds, visibleIds);
            btnAcervoSelectAll.setText(allSelected ? R.string.btn_clear_selection : R.string.btn_select_all);
            btnAcervoSelectAll.setEnabled(!visibleIds.isEmpty() && !isCopying);
        } else {
            acervoSelectionBar.setVisibility(View.GONE);
            acervoBatchFooter.setVisibility(View.GONE);
            acervoNormalHeader.setVisibility(View.VISIBLE);
        }

        adapter.setSelectionState(isSelectionMode, selectedItemIds);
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
                    btnAcervoStartSelection.setVisibility(View.GONE);
                    searchAcervoLayout.setVisibility(View.GONE);
                    acervoFilterScroll.setVisibility(View.GONE);
                    recyclerAcervo.setVisibility(View.GONE);
                    acervoEmptyState.setVisibility(View.VISIBLE);
                    textAcervoEmptyTitle.setText(R.string.acervo_empty_title);
                    textAcervoEmptyDesc.setText(R.string.acervo_empty_desc);
                    btnAcervoOpenFiles.setVisibility(View.VISIBLE);
                } else {
                    toolbarAcervo.setSubtitle(getString(R.string.acervo_subtitle_count, allItems.size()));
                    btnAcervoStartSelection.setVisibility(View.VISIBLE);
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
        visibleItems.clear();
        visibleItems.addAll(filtered);
        adapter.setItems(filtered);
        if (isSelectionMode) {
            syncSelectionUI();
        }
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
        if (isSelectionMode) {
            toggleSelection(item.id);
            return;
        }
        List<AcervoManager.AcervoItem> single = new ArrayList<>(1);
        single.add(item);
        copyAndInsertItems(single);
    }

    @Override
    public void onItemLongClick(AcervoManager.AcervoItem item) {
        if (item == null || isCopying) {
            return;
        }
        if (!isSelectionMode) {
            enterSelectionMode(item.id);
        } else {
            toggleSelection(item.id);
        }
    }

    private void addSelectedItemsBatch() {
        List<AcervoManager.AcervoItem> chosen = new ArrayList<>();
        for (AcervoManager.AcervoItem item : allItems) {
            if (selectedItemIds.contains(item.id)) {
                chosen.add(item);
            }
        }
        if (chosen.isEmpty()) {
            return;
        }
        copyAndInsertItems(chosen);
    }

    private void copyAndInsertItems(List<AcervoManager.AcervoItem> chosenItems) {
        stopPreview();
        isCopying = true;
        final int total = chosenItems.size();
        acervoCopyProgressContainer.setVisibility(View.VISIBLE);
        acervoCopyProgress.setIndeterminate(false);
        acervoCopyProgress.setMax(total);
        acervoCopyProgress.setProgress(0);
        textAcervoCopyStatus.setText(getString(R.string.acervo_batch_copy_progress, 1, total));
        btnAcervoConfirmBatch.setEnabled(false);
        btnAcervoSelectAll.setEnabled(false);

        ioExecutor.execute(() -> {
            List<SoundPad> existing = dbHelper.getAllPads();
            int baseOrder = existing.size();
            long now = System.currentTimeMillis();
            List<SoundPad> toInsert = new ArrayList<>();
            int failCount = 0;

            for (int i = 0; i < total; i++) {
                final int step = i + 1;
                runOnUiThread(() -> textAcervoCopyStatus.setText(getString(R.string.acervo_batch_copy_progress, step, total)));
                AcervoManager.AcervoItem item = chosenItems.get(i);
                try {
                    AudioStorageManager.ImportedAudio imported = acervoManager.copyAcervoItemToOfflineStorage(item);
                    SoundPad pad = new SoundPad();
                    pad.setTitle(imported.title);
                    pad.setFilePath(imported.filePath);
                    pad.setOriginalFileName(imported.originalFileName);
                    pad.setDurationMs(imported.durationMs);
                    pad.setCategory(item.category);
                    pad.setColorHex(pickColorForCategory(item.category, baseOrder + toInsert.size()));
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
                runOnUiThread(() -> acervoCopyProgress.setProgress(done));
            }

            List<Long> insertedIds = dbHelper.insertPads(toInsert);
            final int finalFail = failCount;

            runOnUiThread(() -> {
                isCopying = false;
                acervoCopyProgressContainer.setVisibility(View.GONE);
                if (insertedIds.isEmpty()) {
                    syncSelectionUI();
                    Toast.makeText(this, R.string.import_error_single, Toast.LENGTH_LONG).show();
                    return;
                }
                if (finalFail > 0) {
                    Toast.makeText(this, getString(R.string.acervo_batch_partial_error, insertedIds.size(), finalFail), Toast.LENGTH_LONG).show();
                }

                long[] idsArray = new long[insertedIds.size()];
                for (int i = 0; i < insertedIds.size(); i++) {
                    idsArray[i] = insertedIds.get(i);
                }

                Intent result = new Intent();
                result.putExtra(EXTRA_ADDED_PAD_IDS, idsArray);
                if (idsArray.length == 1) {
                    result.putExtra(EXTRA_ADDED_PAD_ID, idsArray[0]);
                }
                setResult(RESULT_OK, result);
                finish();
            });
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
