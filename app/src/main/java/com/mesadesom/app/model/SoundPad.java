package com.mesadesom.app.model;

public class SoundPad {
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

    public SoundPad() {
        this.colorHex = PAD_COLORS[0];
        this.volume = 1.0f;
        this.loop = false;
    }

    public SoundPad(long id, String title, String filePath, String originalFileName,
                    long durationMs, int colorHex, float volume, boolean loop,
                    int sortOrder, long createdAt) {
        this.id = id;
        this.title = title;
        this.filePath = filePath;
        this.originalFileName = originalFileName;
        this.durationMs = durationMs;
        this.colorHex = colorHex;
        this.volume = clampVolume(volume);
        this.loop = loop;
        this.sortOrder = sortOrder;
        this.createdAt = createdAt;
    }

    public static float clampVolume(float volume) {
        return Math.max(0.0f, Math.min(1.0f, volume));
    }

    public static int colorForIndex(int index) {
        int safeIndex = Math.abs(index) % PAD_COLORS.length;
        return PAD_COLORS[safeIndex];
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
        this.durationMs = durationMs;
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
}
