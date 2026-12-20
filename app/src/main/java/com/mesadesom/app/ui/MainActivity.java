package com.mesadesom.app.ui;

import android.content.ClipData;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.mesadesom.app.R;
import com.mesadesom.app.audio.PlaybackState;
import com.mesadesom.app.audio.SoundPlayerManager;
import com.mesadesom.app.data.AcervoManager;
import com.mesadesom.app.data.AudioStorageManager;
import com.mesadesom.app.data.PadDatabaseHelper;
import com.mesadesom.app.model.SoundPad;
import com.mesadesom.app.util.PadSelectionHelper;
import com.mesadesom.app.util.TextSearchNormalizer;
import com.mesadesom.app.util.TimeFormatter;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity implements SoundPadAdapter.OnPadInteractionListener, SoundPlayerManager.Listener {
    private static final String[] AUDIO_MIME_TYPES = new String[]{"audio/*"};
    private static final String FILTER_ALL = "__ALL__";

    private MaterialToolbar toolbar;
    private LinearLayout selectionBar;
    private ImageButton btnExitSelection;
    private TextView textSelectionCount;
    private MaterialButton btnSelectAll;
    private MaterialButton btnDeleteSelected;
    private LinearLayout organizerBar;
    private EditText editMainSearch;
    private ImageButton btnClearMainSearch;
    private ChipGroup chipGroupCategories;
    private LinearLayout importProgressContainer;
    private TextView textImportStatus;
    private LinearProgressIndicator importProgressBar;
    private RecyclerView recyclerPads;
    private TextView textNoFilterResults;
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
    private AcervoManager acervoManager;
    private SoundPlayerManager playerManager;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();

    private final List<SoundPad> currentPads = new ArrayList<>();
    private final List<SoundPad> visiblePads = new ArrayList<>();
    private final Set<Long> selectedPadIds = new LinkedHashSet<>();
    private final ArrayDeque<Long> pendingTrimPadIds = new ArrayDeque<>();
    private int trimQueueTotal = 0;
    private int trimQueueCompleted = 0;
    private String selectedCategory = FILTER_ALL;
    private String currentSearchQuery = "";
    private int bundledAcervoCount = 0;

    private SoundPad padPendingReplacement = null;
    private AlertDialog currentEditDialog = null;
    private BottomSheetDialog sourceSheetDialog = null;
    private OnBackPressedCallback selectionBackCallback;
    private boolean isSelectionMode = false;
    private boolean userSeekingDeck = false;
    private boolean isImporting = false;
    private boolean rebuildingChips = false;

    private final ActivityResultLauncher<String[]> importMultipleAudiosLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
                if (uris == null || uris.isEmpty()) {
                    return;
                }
                if (uris.size() == 1) {
                    importAudioUris(uris);
                } else {
                    openBatchFileImportWithUris(uris);
                }
            });

    private final ActivityResultLauncher<Intent> batchFileImportLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    long[] addedIds = result.getData().getLongArrayExtra(BatchFileImportActivity.EXTRA_ADDED_PAD_IDS);
                    loadPadsFromDatabase();
                    handleBatchAddedPadIds(addedIds);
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

    private final ActivityResultLauncher<Intent> acervoLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Intent data = result.getData();
                    if (data.getBooleanExtra(AcervoActivity.EXTRA_OPEN_FILE_MANAGER, false)) {
                        openMultiAudioPicker();
                        return;
                    }
                    long[] addedIds = data.getLongArrayExtra(AcervoActivity.EXTRA_ADDED_PAD_IDS);
                    if (addedIds == null || addedIds.length == 0) {
                        long singleId = data.getLongExtra(AcervoActivity.EXTRA_ADDED_PAD_ID, -1L);
                        if (singleId > 0L) {
                            addedIds = new long[]{singleId};
                        }
                    }
                    loadPadsFromDatabase();
                    handleBatchAddedPadIds(addedIds);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        dbHelper = new PadDatabaseHelper(this);
        storageManager = new AudioStorageManager(this);
        acervoManager = new AcervoManager(this);
        playerManager = new SoundPlayerManager(this, this);

        bindViews();
        applyEdgeToEdgeInsets();
        setupToolbar();
        setupSelectionMode();
        setupOrganizerBar();
        setupRecyclerView();
        setupDeckControls();
        setupButtons();

        ioExecutor.execute(() -> {
            int count = acervoManager.getBundledCount();
            runOnUiThread(() -> bundledAcervoCount = count);
        });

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
        if (sourceSheetDialog != null && sourceSheetDialog.isShowing()) {
            sourceSheetDialog.dismiss();
        }
        if (playerManager != null) {
            playerManager.release();
        }
        ioExecutor.shutdown();
    }

    private void bindViews() {
        toolbar = findViewById(R.id.toolbar);
        selectionBar = findViewById(R.id.selectionBar);
        btnExitSelection = findViewById(R.id.btnExitSelection);
        textSelectionCount = findViewById(R.id.textSelectionCount);
        btnSelectAll = findViewById(R.id.btnSelectAll);
        btnDeleteSelected = findViewById(R.id.btnDeleteSelected);
        organizerBar = findViewById(R.id.organizerBar);
        editMainSearch = findViewById(R.id.editMainSearch);
        btnClearMainSearch = findViewById(R.id.btnClearMainSearch);
        chipGroupCategories = findViewById(R.id.chipGroupCategories);
        importProgressContainer = findViewById(R.id.importProgressContainer);
        textImportStatus = findViewById(R.id.textImportStatus);
        importProgressBar = findViewById(R.id.importProgressBar);
        recyclerPads = findViewById(R.id.recyclerPads);
        textNoFilterResults = findViewById(R.id.textNoFilterResults);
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
                showAddSoundSourceSheet();
                return true;
            }
            return false;
        });
    }

    private void setupSelectionMode() {
        selectionBackCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                exitSelectionMode();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, selectionBackCallback);

        btnExitSelection.setOnClickListener(v -> exitSelectionMode());

        btnSelectAll.setOnClickListener(v -> {
            List<Long> visibleIds = collectVisiblePadIds();
            PadSelectionHelper.toggleSelectAllVisible(selectedPadIds, visibleIds);
            syncSelectionUI();
        });

        btnDeleteSelected.setOnClickListener(v -> {
            if (!selectedPadIds.isEmpty()) {
                confirmBatchDeleteDialog();
            }
        });
    }

    private List<Long> collectVisiblePadIds() {
        List<Long> ids = new ArrayList<>(visiblePads.size());
        for (SoundPad pad : visiblePads) {
            ids.add(pad.getId());
        }
        return ids;
    }

    private void enterSelectionMode(long initialPadId) {
        isSelectionMode = true;
        selectedPadIds.clear();
        selectedPadIds.add(initialPadId);
        syncSelectionUI();
    }

    private void exitSelectionMode() {
        if (!isSelectionMode && selectedPadIds.isEmpty()) {
            return;
        }
        isSelectionMode = false;
        selectedPadIds.clear();
        syncSelectionUI();
    }

    private void togglePadSelection(long padId) {
        PadSelectionHelper.toggle(selectedPadIds, padId);
        if (selectedPadIds.isEmpty()) {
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
            toolbar.setVisibility(View.GONE);
            selectionBar.setVisibility(View.VISIBLE);
            fabAddSound.setVisibility(View.GONE);

            int count = selectedPadIds.size();
            if (count == 0) {
                textSelectionCount.setText(R.string.selection_count_zero);
            } else if (count == 1) {
                textSelectionCount.setText(getString(R.string.selection_count_one, count));
            } else {
                textSelectionCount.setText(getString(R.string.selection_count_many, count));
            }

            List<Long> visibleIds = collectVisiblePadIds();
            boolean allVisibleSelected = PadSelectionHelper.areAllSelected(selectedPadIds, visibleIds);
            btnSelectAll.setText(allVisibleSelected ? R.string.btn_clear_selection : R.string.btn_select_all);
            btnSelectAll.setEnabled(!visibleIds.isEmpty());
            btnDeleteSelected.setEnabled(count > 0);
        } else {
            selectionBar.setVisibility(View.GONE);
            toolbar.setVisibility(View.VISIBLE);
            fabAddSound.setVisibility(View.VISIBLE);
        }

        adapter.setSelectionState(isSelectionMode, selectedPadIds);
    }

    private void setupOrganizerBar() {
        editMainSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentSearchQuery = (s != null) ? s.toString() : "";
                btnClearMainSearch.setVisibility(currentSearchQuery.isEmpty() ? View.GONE : View.VISIBLE);
                applyMainFilter();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        btnClearMainSearch.setOnClickListener(v -> editMainSearch.setText(""));

        chipGroupCategories.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (rebuildingChips || checkedIds.isEmpty()) {
                return;
            }
            Chip checked = group.findViewById(checkedIds.get(0));
            if (checked != null && checked.getTag() instanceof String) {
                selectedCategory = (String) checked.getTag();
                applyMainFilter();
            }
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
        btnEmptyImport.setOnClickListener(v -> showAddSoundSourceSheet());
        fabAddSound.setOnClickListener(v -> showAddSoundSourceSheet());
    }

    private void showAddSoundSourceSheet() {
        if (isImporting) {
            return;
        }
        View sheetView = LayoutInflater.from(this).inflate(R.layout.dialog_add_sound_source, null);
        MaterialCardView cardAcervo = sheetView.findViewById(R.id.cardSourceAcervo);
        TextView textAcervoDesc = sheetView.findViewById(R.id.textSourceAcervoDesc);
        MaterialCardView cardFiles = sheetView.findViewById(R.id.cardSourceFiles);
        MaterialCardView cardBatchFiles = sheetView.findViewById(R.id.cardSourceBatchFiles);

        if (bundledAcervoCount > 0) {
            textAcervoDesc.setText(getString(R.string.source_acervo_desc_count, bundledAcervoCount));
        } else {
            textAcervoDesc.setText(R.string.source_acervo_desc_empty);
        }

        BottomSheetDialog sheet = new BottomSheetDialog(this);
        sheet.setContentView(sheetView);

        cardAcervo.setOnClickListener(v -> {
            sheet.dismiss();
            playerManager.stop();
            acervoLauncher.launch(new Intent(this, AcervoActivity.class));
        });

        cardFiles.setOnClickListener(v -> {
            sheet.dismiss();
            openMultiAudioPicker();
        });

        cardBatchFiles.setOnClickListener(v -> {
            sheet.dismiss();
            playerManager.stop();
            Intent intent = new Intent(this, BatchFileImportActivity.class);
            intent.putExtra(BatchFileImportActivity.EXTRA_AUTO_OPEN_PICKER, true);
            batchFileImportLauncher.launch(intent);
        });

        sourceSheetDialog = sheet;
        sheet.show();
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
                rebuildCategoryChips();
                applyMainFilter();
            });
        });
    }

    private void rebuildCategoryChips() {
        rebuildingChips = true;
        chipGroupCategories.removeAllViews();

        Map<String, Integer> counts = new LinkedHashMap<>();
        for (SoundPad pad : currentPads) {
            String cat = pad.getCategory();
            Integer prev = counts.get(cat);
            counts.put(cat, prev == null ? 1 : prev + 1);
        }

        if (!FILTER_ALL.equals(selectedCategory) && !counts.containsKey(selectedCategory)) {
            selectedCategory = FILTER_ALL;
        }

        Chip allChip = createCategoryChip(getString(R.string.filter_all_count, currentPads.size()), FILTER_ALL);
        allChip.setChecked(FILTER_ALL.equals(selectedCategory));
        chipGroupCategories.addView(allChip);

        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            String label = entry.getKey() + " (" + entry.getValue() + ")";
            Chip chip = createCategoryChip(label, entry.getKey());
            chip.setChecked(entry.getKey().equals(selectedCategory));
            chipGroupCategories.addView(chip);
        }
        rebuildingChips = false;
    }

    private Chip createCategoryChip(String text, String categoryTag) {
        Chip chip = new Chip(this);
        chip.setId(View.generateViewId());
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

    private void applyMainFilter() {
        int totalCount = currentPads.size();
        if (totalCount == 0) {
            visiblePads.clear();
            if (isSelectionMode) {
                exitSelectionMode();
            }
            organizerBar.setVisibility(View.GONE);
            emptyStateView.setVisibility(View.VISIBLE);
            textNoFilterResults.setVisibility(View.GONE);
            recyclerPads.setVisibility(View.GONE);
            toolbar.setSubtitle(R.string.subtitle_empty);
            adapter.setPads(currentPads);
            return;
        }

        organizerBar.setVisibility(View.VISIBLE);
        emptyStateView.setVisibility(View.GONE);
        if (totalCount == 1) {
            toolbar.setSubtitle(getString(R.string.subtitle_count_one, totalCount));
        } else {
            toolbar.setSubtitle(getString(R.string.subtitle_count_many, totalCount));
        }

        List<SoundPad> filtered = new ArrayList<>();
        for (SoundPad pad : currentPads) {
            boolean matchesCategory = FILTER_ALL.equals(selectedCategory) || selectedCategory.equals(pad.getCategory());
            boolean matchesQuery = TextSearchNormalizer.matches(currentSearchQuery, pad.getTitle(), pad.getCategory());
            if (matchesCategory && matchesQuery) {
                filtered.add(pad);
            }
        }

        visiblePads.clear();
        visiblePads.addAll(filtered);
        adapter.setPads(filtered);
        if (isSelectionMode) {
            syncSelectionUI();
        }
        if (filtered.isEmpty()) {
            recyclerPads.setVisibility(View.GONE);
            textNoFilterResults.setVisibility(View.VISIBLE);
        } else {
            textNoFilterResults.setVisibility(View.GONE);
            recyclerPads.setVisibility(View.VISIBLE);
        }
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
                    pad.setCategory(SoundPad.DEFAULT_CATEGORY);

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
                rebuildCategoryChips();
                applyMainFilter();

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
                    rebuildCategoryChips();
                    applyMainFilter();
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

    @Override
    public void onPadClick(SoundPad pad) {
        if (isSelectionMode) {
            togglePadSelection(pad.getId());
            return;
        }
        playerManager.onPadClicked(pad);
    }

    @Override
    public void onPadLongClick(SoundPad pad) {
        if (!isSelectionMode) {
            enterSelectionMode(pad.getId());
        } else {
            togglePadSelection(pad.getId());
        }
    }

    @Override
    public void onPadTrimClick(SoundPad pad) {
        if (isSelectionMode) {
            togglePadSelection(pad.getId());
            return;
        }
        openTrimmer(pad);
    }

    @Override
    public void onPadOptionsClick(SoundPad pad) {
        if (isSelectionMode) {
            togglePadSelection(pad.getId());
            return;
        }
        showEditPadDialog(pad);
    }

    private void openBatchFileImportWithUris(List<Uri> uris) {
        playerManager.stop();
        Intent intent = new Intent(this, BatchFileImportActivity.class);
        ClipData clipData = ClipData.newUri(getContentResolver(), "audios", uris.get(0));
        for (int i = 1; i < uris.size(); i++) {
            clipData.addItem(new ClipData.Item(uris.get(i)));
        }
        intent.setClipData(clipData);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        batchFileImportLauncher.launch(intent);
    }

    private void handleBatchAddedPadIds(long[] addedIds) {
        if (addedIds == null || addedIds.length == 0) {
            return;
        }
        if (addedIds.length == 1) {
            pendingTrimPadIds.clear();
            trimQueueTotal = 0;
            trimQueueCompleted = 0;
            openTrimmerById(addedIds[0]);
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.batch_added_dialog_title, addedIds.length))
                .setMessage(R.string.batch_added_dialog_message)
                .setNegativeButton(R.string.batch_added_trim_queue, (d, which) -> {
                    pendingTrimPadIds.clear();
                    for (long id : addedIds) {
                        pendingTrimPadIds.add(id);
                    }
                    trimQueueTotal = addedIds.length;
                    trimQueueCompleted = 0;
                    openNextPendingTrimmer();
                })
                .setPositiveButton(R.string.batch_added_go_to_board, null)
                .show();
    }

    private void openTrimmer(SoundPad pad) {
        if (pad == null) {
            return;
        }
        pendingTrimPadIds.clear();
        trimQueueTotal = 0;
        trimQueueCompleted = 0;
        openTrimmerById(pad.getId());
    }

    private void openNextPendingTrimmer() {
        Long nextId = pendingTrimPadIds.pollFirst();
        if (nextId != null) {
            trimQueueCompleted++;
            openTrimmerById(nextId, trimQueueCompleted, trimQueueTotal);
        } else {
            trimQueueTotal = 0;
            trimQueueCompleted = 0;
        }
    }

    private void openTrimmerById(long padId) {
        openTrimmerById(padId, 0, 0);
    }

    private void openTrimmerById(long padId, int queueIndex, int queueTotal) {
        playerManager.stop();
        Intent intent = new Intent(this, TrimAudioActivity.class);
        intent.putExtra(TrimAudioActivity.EXTRA_PAD_ID, padId);
        if (queueTotal > 1 && queueIndex > 0) {
            intent.putExtra(TrimAudioActivity.EXTRA_QUEUE_INDEX, queueIndex);
            intent.putExtra(TrimAudioActivity.EXTRA_QUEUE_TOTAL, queueTotal);
        }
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

    private SoundPad findPadInAll(long padId) {
        for (SoundPad pad : currentPads) {
            if (pad.getId() == padId) {
                return pad;
            }
        }
        return null;
    }

    private void updateDeckUI(long activePadId, PlaybackState state, int positionMs, int durationMs) {
        if (activePadId == -1L || state == PlaybackState.IDLE) {
            nowPlayingDeck.setVisibility(View.GONE);
            return;
        }

        SoundPad activePad = findPadInAll(activePadId);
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
        TextInputEditText editCategory = dialogView.findViewById(R.id.editPadCategory);
        LinearLayout categoryPresetContainer = dialogView.findViewById(R.id.categoryPresetContainer);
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
        editCategory.setText(pad.getCategory());
        buildCategoryPresetChips(categoryPresetContainer, editCategory);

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

            String newCat = (editCategory.getText() != null) ? editCategory.getText().toString().trim() : "";
            pad.setTitle(newName);
            pad.setCategory(newCat);
            pad.setColorHex(selectedColor[0]);
            pad.setVolume(seekVolume.getProgress() / 100f);
            pad.setLoop(switchLoop.isChecked());

            ioExecutor.execute(() -> {
                dbHelper.updatePad(pad);
                List<SoundPad> updated = dbHelper.getAllPads();
                runOnUiThread(() -> {
                    currentPads.clear();
                    currentPads.addAll(updated);
                    rebuildCategoryChips();
                    applyMainFilter();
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

    private void buildCategoryPresetChips(LinearLayout container, TextInputEditText targetInput) {
        String[] presets = new String[]{
                SoundPad.CATEGORY_CORNETA,
                SoundPad.CATEGORY_CANCOES,
                SoundPad.DEFAULT_CATEGORY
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
            chip.setOnClickListener(v -> targetInput.setText(preset));
            container.addView(chip);
        }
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

    private void confirmBatchDeleteDialog() {
        int count = selectedPadIds.size();
        if (count <= 0) {
            return;
        }
        String title = (count == 1)
                ? getString(R.string.confirm_batch_delete_title_one)
                : getString(R.string.confirm_batch_delete_title_many, count);
        String message = (count == 1)
                ? getString(R.string.confirm_batch_delete_message_one)
                : getString(R.string.confirm_batch_delete_message_many, count);

        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton(R.string.btn_cancel, null)
                .setPositiveButton(R.string.btn_delete_short, (d, which) -> deleteSelectedPads())
                .show();
    }

    private void deleteSelectedPads() {
        if (selectedPadIds.isEmpty()) {
            return;
        }
        final Set<Long> idsToDelete = new HashSet<>(selectedPadIds);
        if (idsToDelete.contains(playerManager.getActivePadId())) {
            playerManager.stop();
        }

        final List<String> pathsToDelete = new ArrayList<>();
        for (SoundPad pad : currentPads) {
            if (idsToDelete.contains(pad.getId()) && pad.getFilePath() != null) {
                pathsToDelete.add(pad.getFilePath());
            }
        }

        exitSelectionMode();

        ioExecutor.execute(() -> {
            int deletedCount = dbHelper.deletePads(idsToDelete);
            for (String path : pathsToDelete) {
                storageManager.deleteLocalFile(path);
            }
            List<SoundPad> updated = dbHelper.getAllPads();
            final int finalCount = (deletedCount > 0) ? deletedCount : idsToDelete.size();
            runOnUiThread(() -> {
                currentPads.clear();
                currentPads.addAll(updated);
                rebuildCategoryChips();
                applyMainFilter();
                if (finalCount == 1) {
                    Toast.makeText(this, R.string.pad_deleted, Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, getString(R.string.pads_deleted_many, finalCount), Toast.LENGTH_SHORT).show();
                }
            });
        });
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
                rebuildCategoryChips();
                applyMainFilter();
                Toast.makeText(this, R.string.pad_deleted, Toast.LENGTH_SHORT).show();
            });
        });
    }
}
