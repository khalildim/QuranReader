package org.quranreader.model;

public record Download(String code, int surah, String quality, String status, long bytes,
                       long total, String path, String hash, String error, String timingsJson) {
    public String key() { return code + ":" + surah; }
    public boolean ready() { return "ready".equals(status); }
    public double progress() { return total > 0 ? Math.min(1, (double) bytes / total) : -1; }
}
