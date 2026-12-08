package org.quranreader.model;

import java.util.List;

public record Recitation(String code, String nameAr, String nameEn, String style,
                         List<Integer> surahs, boolean hasTimings) {
    public Recitation {
        if (code == null || !code.matches("[a-z0-9-]+/r[0-9]+")) throw new IllegalArgumentException("Invalid recitation code");
        surahs = List.copyOf(surahs);
        if (surahs.stream().anyMatch(n -> n < 1 || n > 114)) throw new IllegalArgumentException("Invalid surah");
    }
    public String name(boolean arabic) { return arabic ? nameAr : nameEn; }
    public String directory() { return code.replace('/', '_'); }
}
