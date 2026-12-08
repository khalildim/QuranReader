package org.quranreader.model;

import java.net.URI;
import java.util.List;

public record AudioFile(String quality, URI url, long bytes, String sha256,
                        double duration, List<String> timingLevels) {
    public AudioFile {
        if (url == null || !("https".equals(url.getScheme()) ||
                "http".equals(url.getScheme()) && ("localhost".equals(url.getHost()) || "127.0.0.1".equals(url.getHost()))))
            throw new IllegalArgumentException("Audio requires HTTPS");
        if (sha256 != null && !sha256.matches("[a-fA-F0-9]{64}")) throw new IllegalArgumentException("Invalid checksum");
        timingLevels = List.copyOf(timingLevels);
    }
}
