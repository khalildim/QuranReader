package org.quranreader;

import java.io.IOException;
import java.nio.file.*;
import java.util.Optional;
import java.util.Properties;

public final class BookmarkStore {
    public record Bookmark(String reciterId, int trackIndex, double seconds) {
        public Bookmark {
            if (reciterId == null || reciterId.isBlank() || trackIndex / 1000 < 1
                    || trackIndex / 1000 > 114 || !Double.isFinite(seconds) || seconds < 0) {
                throw new IllegalArgumentException("Invalid saved playback position.");
            }
        }
        public int surah() { return trackIndex / 1000; }
    }

    private final Path path;

    public BookmarkStore(Path path) { this.path = path.toAbsolutePath(); }

    public static BookmarkStore userStore() {
        String override = System.getProperty("quranreader.settingsFile");
        return new BookmarkStore(override == null
                ? Path.of(System.getProperty("user.home"), ".quranreader", "playback.properties")
                : Path.of(override));
    }

    public Optional<Bookmark> load() throws IOException {
        if (!Files.exists(path)) return Optional.empty();
        var values = new Properties();
        try (var input = Files.newInputStream(path)) {
            values.load(input);
        } catch (IllegalArgumentException e) {
            throw new IOException("The saved playback position is invalid.", e);
        }
        try {
            return Optional.of(new Bookmark(values.getProperty("reciter"),
                    Integer.parseInt(values.getProperty("track")),
                    Double.parseDouble(values.getProperty("seconds"))));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new IOException("The saved playback position is invalid.", e);
        }
    }

    public void save(Bookmark bookmark) throws IOException {
        Files.createDirectories(path.getParent());
        var values = new Properties();
        values.setProperty("reciter", bookmark.reciterId());
        values.setProperty("track", Integer.toString(bookmark.trackIndex()));
        values.setProperty("seconds", Double.toString(bookmark.seconds()));
        Path temporary = Files.createTempFile(path.getParent(), "playback-", ".tmp");
        try {
            try (var output = Files.newOutputStream(temporary)) {
                values.store(output, "Quran Reader playback position");
            }
            try {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally { Files.deleteIfExists(temporary); }
    }
}
