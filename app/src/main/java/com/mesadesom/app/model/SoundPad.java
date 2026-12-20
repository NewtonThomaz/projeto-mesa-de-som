package com.mesadesom.app.model;

public class SoundPad {
    public static final long MIN_TRIM_SEGMENT_MS = 200L;

    public static final String DEFAULT_CATEGORY = "Meus Áudios";
    public static final String CATEGORY_CORNETA = "Toques de Corneta";
    public static final String CATEGORY_CANCOES = "Canções";

    public static final int[] PAD_COLORS = new int[]{
            0xFF10B981, // Esmeralda
            0xFF06B6D4, // Ciano
            0xFF3B82F6, // Azul
            0xFF8B5CF6, // Violeta
            0xFFF43F5E, // Rosa
            0xFFF59E0B, // Âmbar
            0xFFF97316, // Laranja
            0xFF84CC16  // Lima
    };

    private long id;
    private String title;
    private String filePath;
    private String originalFileName;
    private long durationMs;
    private int colorHex;
    private float volume;
    private boolean loop;
    private int sortOrder;
    private long createdAt;
    private long trimStartMs;
    private long trimEndMs;
    private String category;

    public SoundPad() {
        this.colorHex = PAD_COLORS[0];
        this.volume = 1.0f;
        this.loop = false;
        this.trimStartMs = 0L;
        this.trimEndMs = 0L;
        this.category = DEFAULT_CATEGORY;
    }

    public SoundPad(long id, String title, String filePath, String originalFileName,
                    long durationMs, int colorHex, float volume, boolean loop,
                    int sortOrder, long createdAt) {
        this(id, title, filePath, originalFileName, durationMs, colorHex, volume, loop,
                sortOrder, createdAt, 0L, 0L, DEFAULT_CATEGORY);
    }

    public SoundPad(long id, String title, String filePath, String originalFileName,
                    long durationMs, int colorHex, float volume, boolean loop,
                    int sortOrder, long createdAt, long trimStartMs, long trimEndMs) {
        this(id, title, filePath, originalFileName, durationMs, colorHex, volume, loop,
                sortOrder, createdAt, trimStartMs, trimEndMs, DEFAULT_CATEGORY);
    }

    public SoundPad(long id, String title, String filePath, String originalFileName,
                    long durationMs, int colorHex, float volume, boolean loop,
                    int sortOrder, long createdAt, long trimStartMs, long trimEndMs,
                    String category) {
        this.id = id;
        this.title = title;
        this.filePath = filePath;
        this.originalFileName = originalFileName;
        this.durationMs = Math.max(0L, durationMs);
        this.colorHex = colorHex;
        this.volume = clampVolume(volume);
        this.loop = loop;
        this.sortOrder = sortOrder;
        this.createdAt = createdAt;
        this.trimStartMs = Math.max(0L, trimStartMs);
        this.trimEndMs = Math.max(0L, trimEndMs);
        this.category = sanitizeCategory(category);
    }

    public static String sanitizeCategory(String category) {
        if (category == null) {
            return DEFAULT_CATEGORY;
        }
        String trimmed = category.trim();
        return trimmed.isEmpty() ? DEFAULT_CATEGORY : trimmed;
    }

    public static float clampVolume(float volume) {
        return Math.max(0.0f, Math.min(1.0f, volume));
    }

    public static int colorForIndex(int index) {
        int safeIndex = Math.abs(index) % PAD_COLORS.length;
        return PAD_COLORS[safeIndex];
    }

    public long getEffectiveStartMs() {
        if (durationMs <= MIN_TRIM_SEGMENT_MS) {
            return 0L;
        }
        return Math.max(0L, Math.min(trimStartMs, durationMs - MIN_TRIM_SEGMENT_MS));
    }

    public long getEffectiveEndMs() {
        if (durationMs <= 0L) {
            return 0L;
        }
        if (trimEndMs <= 0L || trimEndMs > durationMs) {
            return durationMs;
        }
        long minEnd = getEffectiveStartMs() + Math.min(MIN_TRIM_SEGMENT_MS, durationMs);
        return Math.min(durationMs, Math.max(minEnd, trimEndMs));
    }

    public long getEffectiveDurationMs() {
        return Math.max(0L, getEffectiveEndMs() - getEffectiveStartMs());
    }

    public boolean hasCustomTrim() {
        return durationMs > 0L && (getEffectiveStartMs() > 0L || getEffectiveEndMs() < durationMs);
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getFilePath() {
        return filePath;
    }

    public void setFilePath(String filePath) {
        this.filePath = filePath;
    }

    public String getOriginalFileName() {
        return originalFileName;
    }

    public void setOriginalFileName(String originalFileName) {
        this.originalFileName = originalFileName;
    }

    public long getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(long durationMs) {
        this.durationMs = Math.max(0L, durationMs);
    }

    public int getColorHex() {
        return colorHex;
    }

    public void setColorHex(int colorHex) {
        this.colorHex = colorHex;
    }

    public float getVolume() {
        return volume;
    }

    public void setVolume(float volume) {
        this.volume = clampVolume(volume);
    }

    public boolean isLoop() {
        return loop;
    }

    public void setLoop(boolean loop) {
        this.loop = loop;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public long getTrimStartMs() {
        return trimStartMs;
    }

    public void setTrimStartMs(long trimStartMs) {
        this.trimStartMs = Math.max(0L, trimStartMs);
    }

    public long getTrimEndMs() {
        return trimEndMs;
    }

    public void setTrimEndMs(long trimEndMs) {
        this.trimEndMs = Math.max(0L, trimEndMs);
    }

    public String getCategory() {
        return sanitizeCategory(category);
    }

    public void setCategory(String category) {
        this.category = sanitizeCategory(category);
    }
}
