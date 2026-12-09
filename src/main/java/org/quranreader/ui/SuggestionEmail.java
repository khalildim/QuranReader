package org.quranreader.ui;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public final class SuggestionEmail {
    public static final String RECIPIENT = "khalildimassi09@gmail.com";
    public static final int MAX_LENGTH = 2000;

    private SuggestionEmail() { }

    public static URI compose(String message) {
        if (message == null || message.isBlank() || message.length() > MAX_LENGTH)
            throw new IllegalArgumentException("Write a suggestion of up to " + MAX_LENGTH + " characters.");
        // Encode all user text as the body; it can never add recipients or mail headers.
        return URI.create("mailto:" + RECIPIENT + "?subject=" + encode("Quran Reader suggestion")
                + "&body=" + encode(message.strip().replace("\r\n", "\n").replace("\n", "\r\n")));
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
