package org.quranreader.data;

import java.io.IOException;
import java.nio.file.*;

public record AppPaths(Path root) {
    public AppPaths { root = root.toAbsolutePath().normalize(); }
    public static AppPaths user() throws IOException {
        String override = System.getProperty("quranreader.dataDir");
        String local = System.getenv("LOCALAPPDATA");
        Path root = override != null ? Path.of(override) : local != null
                ? Path.of(local, "QuranReader") : Path.of(System.getProperty("user.home"), ".quranreader");
        var paths = new AppPaths(root);
        Files.createDirectories(paths.audio());
        return paths;
    }
    public Path audio() { return root.resolve("audio"); }
    public Path database() { return root.resolve("library.db"); }
    public Path signals() { return root.resolve("signals"); }
    public Path updates() { return root.resolve("updates"); }
}
