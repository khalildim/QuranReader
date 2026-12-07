package org.quranreader;

import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import models.Reciter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LibraryAndBookmarkTest {
    @TempDir Path directory;

    @Test void loadsCompleteUtf8LibraryFromClasspath() throws IOException {
        var surahs = QuranLibrary.loadSurahs();
        assertEquals(114, surahs.size());
        assertEquals("الفاتحة", surahs.get(0).getArName());
        assertEquals(114, surahs.get(113).getNumber());
        assertFalse(QuranLibrary.loadReciters().isEmpty());
        assertThrows(IOException.class, () -> JsonParser.readResource("/missing.json"));
    }

    @Test void indexesOpeningTracksAndGapsButIgnoresUnrelatedFiles() throws IOException {
        for (String name : List.of("001000.mp3", "001002.mp3", "114006.mp3", "bismillah.mp3",
                "9.mp3", "000_test_008006.mp3", "115001.mp3", "000000.mp3", "001001.mp3.bak")) {
            Files.createFile(directory.resolve(name));
        }
        Files.createDirectory(directory.resolve("002001.mp3"));
        var result = AudioCatalog.scan(new Reciter("id", "name", directory.toString(), "%06d.mp3"));
        assertEquals(List.of(1000, 1002, 114006), result.stream().map(AudioTrack::index).toList());
    }

    @Test void filenamesAreIndependentOfDisplayLocale() throws IOException {
        Files.createFile(directory.resolve("001001.mp3"));
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("ar"));
            assertEquals(1, AudioCatalog.scan(new Reciter("id", "name", directory.toString(), "%06d.mp3")).size());
        } finally { Locale.setDefault(previous); }
    }

    @Test void missingAndEmptyFoldersAndInvalidPatternsProduceClearErrors() {
        assertThrows(IOException.class, () -> AudioCatalog.scan(
                new Reciter("id", "name", directory.resolve("missing").toString(), "%06d.mp3")));
        assertThrows(IOException.class, () -> AudioCatalog.scan(
                new Reciter("id", "name", directory.toString(), "%06d.mp3")));
        assertThrows(IOException.class, () -> AudioCatalog.scan(
                new Reciter("id", "name", directory.toString(), "%s.mp3")));
    }

    @Test void bookmarkRoundTripsAndReplacesPreviousValue() throws IOException {
        var store = new BookmarkStore(directory.resolve("settings/playback.properties"));
        assertTrue(store.load().isEmpty());
        var first = new BookmarkStore.Bookmark("reader-1", 1000, 12.75);
        store.save(first);
        assertEquals(first, store.load().orElseThrow());
        var second = new BookmarkStore.Bookmark("reader-2", 114006, 40);
        store.save(second);
        assertEquals(second, store.load().orElseThrow());
        try (var files = Files.list(directory.resolve("settings"))) {
            assertEquals(1, files.count(), "Temporary files must be cleaned up");
        }
    }

    @Test void malformedBookmarkDoesNotBecomeInvalidPlaybackState() throws IOException {
        Path path = directory.resolve("playback.properties");
        Files.writeString(path, "reciter=test\ntrack=999999\nseconds=NaN\n");
        assertThrows(IOException.class, () -> new BookmarkStore(path).load());
        Files.writeString(path, "reciter=\\uZZZZ");
        assertThrows(IOException.class, () -> new BookmarkStore(path).load());
        assertThrows(IllegalArgumentException.class, () -> new BookmarkStore.Bookmark("reader", 1001, -1));
    }
}
