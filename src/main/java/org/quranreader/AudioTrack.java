package org.quranreader;

import java.nio.file.Path;

public record AudioTrack(int index, Path path) {
    public int surah() { return index / 1000; }
    public int ayah() { return index % 1000; }
}
