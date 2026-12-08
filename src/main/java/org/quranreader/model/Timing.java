package org.quranreader.model;

public record Timing(int ayah, long startMs, long endMs) {
    public Timing {
        if (ayah < -1 || ayah > 286 || startMs < 0 || endMs <= startMs)
            throw new IllegalArgumentException("Invalid ayah timing");
    }
}
