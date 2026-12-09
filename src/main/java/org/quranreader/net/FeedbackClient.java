package org.quranreader.net;

import com.google.gson.*;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.Map;

/** Sends only an explicit user submission. There are deliberately no automatic POST retries. */
public final class FeedbackClient {
    public static final int MAX_LENGTH = 2000;
    private static final Gson JSON = new Gson();
    private final HttpClient http;
    private final URI endpoint;
    private final String accessKey;
    private final String version;

    public FeedbackClient(String accessKey, String version) {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(),
                URI.create("https://api.web3forms.com/submit"), accessKey, version);
    }
    public FeedbackClient(HttpClient http, URI endpoint, String accessKey, String version) {
        this.http = http; this.endpoint = endpoint; this.accessKey = accessKey; this.version = version;
        if (!"https".equals(endpoint.getScheme()) && !"localhost".equals(endpoint.getHost()))
            throw new IllegalArgumentException("Feedback requires HTTPS");
    }
    public boolean configured() {
        return accessKey != null && accessKey.matches("[a-fA-F0-9-]{36}");
    }
    public void submit(String message) throws IOException, InterruptedException {
        if (!configured()) throw new IOException("Suggestion delivery is not configured");
        if (message == null || message.isBlank() || message.length() > MAX_LENGTH)
            throw new IllegalArgumentException("Invalid suggestion length");
        String payload = JSON.toJson(Map.of("access_key", accessKey, "subject", "Quran Reader suggestion",
                "from_name", "Quran Reader", "message", message.strip(), "app_version", version, "botcheck", ""));
        var request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(25))
                .header("Content-Type", "application/json").header("Accept", "application/json")
                .header("User-Agent", "QuranReader/" + version)
                .POST(HttpRequest.BodyPublishers.ofString(payload)).build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 429) throw new RateLimitException();
        if (response.statusCode() < 200 || response.statusCode() >= 300 || response.body().length() > 64_000)
            throw new IOException("Suggestion was not confirmed");
        try {
            var body = JsonParser.parseString(response.body()).getAsJsonObject();
            if (!body.has("success") || !body.get("success").getAsBoolean())
                throw new IOException("Suggestion was not accepted");
        } catch (JsonParseException | IllegalStateException e) {
            throw new IOException("Unexpected suggestion service response", e);
        }
    }
    public static final class RateLimitException extends IOException {
        public RateLimitException() { super("Please wait before submitting again"); }
    }
}
