package org.quranreader.net;

import com.google.gson.*;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.security.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.DoubleConsumer;

/** Public GitHub releases; bounded downloads, exact asset names and SHA-256 verification. */
public final class UpdateClient {
    public record Release(ReleaseVersion version, URI url, long size, String sha256) {
        public Release {
            if (size < 2 || size > MAX_INSTALLER || !sha256.matches("[a-fA-F0-9]{64}"))
                throw new IllegalArgumentException("Invalid installer metadata");
        }
        public String fileName() { return "QuranReader-" + version + "-Setup.exe"; }
    }
    private static final long MAX_INSTALLER = 500L * 1024 * 1024;
    private final HttpClient http;
    private final String repository;
    private final URI api;
    private final URI downloads;

    public UpdateClient(String repository) {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL).build(), repository,
                URI.create("https://api.github.com/"), URI.create("https://github.com/"));
    }
    // Local HTTP integration tests exercise the real parser/streaming path without GitHub writes.
    UpdateClient(HttpClient http, String repository, URI api, URI downloads) {
        if (!repository.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")) throw new IllegalArgumentException("Invalid repository");
        this.http = http; this.repository = repository; this.api = api; this.downloads = downloads;
    }
    public Optional<Release> latest() throws IOException, InterruptedException {
        var response = send(api.resolve("repos/" + repository + "/releases/latest"),
                HttpResponse.BodyHandlers.ofByteArray(), 4 * 1024 * 1024, d -> {}, 30);
        if (response.statusCode() == 404) return Optional.empty();
        requireOK(response);
        try {
            var json = JsonParser.parseString(new String(response.body(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            if (json.get("draft").getAsBoolean() || json.get("prerelease").getAsBoolean()) return Optional.empty();
            String tag = json.get("tag_name").getAsString();
            var version = ReleaseVersion.parse(tag);
            String name = "QuranReader-" + version + "-Setup.exe";
            URI expected = downloads.resolve(repository + "/releases/download/" + tag + "/" + name);
            JsonObject installer = null, checksum = null;
            for (var element : json.getAsJsonArray("assets")) {
                var asset = element.getAsJsonObject();
                if (name.equals(asset.get("name").getAsString())) {
                    if (installer != null) throw new IOException("Duplicate installer");
                    installer = asset;
                }
                if ((name + ".sha256").equals(asset.get("name").getAsString())) checksum = asset;
            }
            if (installer == null) throw new IOException("Release has no Windows installer");
            if (!expected.toString().equals(installer.get("browser_download_url").getAsString()))
                throw new IOException("Unexpected installer location");
            String hash = installer.has("digest") && !installer.get("digest").isJsonNull() ? installer.get("digest").getAsString() : "";
            if (hash.matches("sha256:[a-fA-F0-9]{64}")) hash = hash.substring(7);
            else {
                if (checksum == null || !(expected + ".sha256").equals(checksum.get("browser_download_url").getAsString()))
                    throw new IOException("Missing installer checksum");
                var sidecar = send(URI.create(expected + ".sha256"), HttpResponse.BodyHandlers.ofByteArray(), 4096, d -> {}, 30);
                requireOK(sidecar);
                String[] fields = new String(sidecar.body(), java.nio.charset.StandardCharsets.UTF_8).strip().split("\\s+");
                if (fields.length != 2 || !fields[1].replaceFirst("^\\*", "").equals(name))
                    throw new IOException("Invalid checksum file");
                hash = fields[0];
            }
            return Optional.of(new Release(version, expected, installer.get("size").getAsLong(), hash.toLowerCase(Locale.ROOT)));
        } catch (IllegalArgumentException | IllegalStateException | NullPointerException e) {
            throw new IOException("Invalid release metadata", e);
        }
    }
    public Path download(Release release, Path directory, DoubleConsumer progress) throws IOException, InterruptedException {
        Files.createDirectories(directory);
        Path target = directory.resolve(release.fileName());
        if (Files.isRegularFile(target)) {
            try { verify(release, target); progress.accept(1); return target; }
            catch (IOException ignored) { /* Replace only after a fully verified new transfer. */ }
        }
        if (Files.getFileStore(directory).getUsableSpace() < release.size() + 16 * 1024 * 1024)
            throw new IOException("Not enough disk space");
        Path partial = Files.createTempFile(directory, release.fileName(), ".part");
        try {
            var response = send(release.url(), HttpResponse.BodyHandlers.ofFile(partial), release.size(), progress, 600);
            requireOK(response);
            verify(release, partial);
            try { Files.move(partial, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException e) { Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING); }
            progress.accept(1);
            return target;
        } finally { Files.deleteIfExists(partial); }
    }
    public static void verify(Release release, Path path) throws IOException {
        if (Files.size(path) != release.size()) throw new IOException("Installer size mismatch");
        try (var input = Files.newInputStream(path)) {
            if (input.read() != 'M' || input.read() != 'Z') throw new IOException("Invalid Windows installer");
        }
        try (var input = Files.newInputStream(path)) {
            var digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Verification cancelled");
                digest.update(buffer, 0, count);
            }
            if (!HexFormat.of().formatHex(digest.digest()).equalsIgnoreCase(release.sha256()))
                throw new IOException("Installer checksum mismatch");
        } catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }
    private <T> HttpResponse<T> send(URI uri, HttpResponse.BodyHandler<T> body, long limit,
                                    DoubleConsumer progress, int seconds) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(seconds))
                .header("Accept", "application/vnd.github+json").header("User-Agent", "QuranReader-Updater").GET().build();
        var future = http.sendAsync(request, info -> new LimitedSubscriber<>(body.apply(info), limit, progress));
        try { return future.get(seconds, TimeUnit.SECONDS); }
        catch (TimeoutException e) { throw new IOException("Update request timed out", e); }
        catch (ExecutionException e) { throw new IOException("Update request failed", e.getCause()); }
        finally { if (!future.isDone()) future.cancel(true); }
    }
    private static void requireOK(HttpResponse<?> response) throws IOException {
        if (response.statusCode() != 200) throw new IOException("Update server returned " + response.statusCode());
    }
    private static final class LimitedSubscriber<T> implements HttpResponse.BodySubscriber<T> {
        private final HttpResponse.BodySubscriber<T> delegate;
        private final long limit;
        private final DoubleConsumer progress;
        private Flow.Subscription subscription;
        private long received, lastProgress;
        private boolean failed;
        LimitedSubscriber(HttpResponse.BodySubscriber<T> delegate, long limit, DoubleConsumer progress) {
            this.delegate = delegate; this.limit = limit; this.progress = progress;
        }
        public CompletionStage<T> getBody() { return delegate.getBody(); }
        public void onSubscribe(Flow.Subscription value) { subscription = value; delegate.onSubscribe(value); }
        public void onNext(List<ByteBuffer> buffers) {
            if (failed) return;
            for (var buffer : buffers) received += buffer.remaining();
            if (received > limit) {
                failed = true; subscription.cancel(); delegate.onError(new IOException("Response exceeds expected size")); return;
            }
            delegate.onNext(buffers);
            long now = System.nanoTime();
            if (now - lastProgress > 200_000_000L) { lastProgress = now; progress.accept((double)received / limit); }
        }
        public void onError(Throwable error) { if (!failed) { failed = true; delegate.onError(error); } }
        public void onComplete() { if (!failed) delegate.onComplete(); }
    }
}
