package org.quranreader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import java.util.regex.Pattern;
import models.Reciter;

/** Index existing files; a missing file is not necessarily a surah boundary. */
public final class AudioCatalog {
    private AudioCatalog() { }

    public static List<AudioTrack> scan(Reciter reciter) throws IOException {
        String format = reciter.getPattern();
        var placeholder = Pattern.compile("%0?\\d*d").matcher(format);
        if (!placeholder.find()) throw new IOException("Audio filename pattern needs one integer placeholder.");
        int start = placeholder.start();
        int end = placeholder.end();
        if (placeholder.find()) throw new IOException("Audio filename pattern has multiple placeholders.");
        var names = Pattern.compile(Pattern.quote(format.substring(0, start)) + "(\\d{1,9})"
                + Pattern.quote(format.substring(end)));
        Path directory = Path.of(reciter.getPath());
        if (!Files.isDirectory(directory)) throw new IOException("Audio folder not found: " + directory);
        var tracks = new TreeMap<Integer, AudioTrack>();
        try (var files = Files.newDirectoryStream(directory)) {
            for (Path file : files) {
                if (Thread.currentThread().isInterrupted()) throw new IOException("Audio scan cancelled.");
                var match = names.matcher(file.getFileName().toString());
                if (!match.matches() || !Files.isRegularFile(file)) continue;
                int index = Integer.parseInt(match.group(1));
                if (index / 1000 < 1 || index / 1000 > 114) continue;
                if (!String.format(Locale.ROOT, format, index).equals(file.getFileName().toString())) continue;
                tracks.put(index, new AudioTrack(index, file));
            }
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid audio filename pattern: " + format, e);
        }
        if (tracks.isEmpty()) throw new IOException("No matching audio files in " + directory);
        return List.copyOf(tracks.values());
    }
}
