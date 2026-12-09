package org.quranreader.net;

import static org.junit.jupiter.api.Assertions.*;
import com.google.gson.*;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.*;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

class OnlineFeaturesTest {
    @TempDir Path temp;
    HttpServer server;
    URI base;
    HttpClient http;
    String metadata;
    byte[] installer = "MZ local installer fixture".getBytes(StandardCharsets.UTF_8);
    String checksum;
    int apiStatus = 200, feedbackStatus = 200;
    String feedbackBody = "{\"success\":true}";
    final AtomicInteger submissions = new AtomicInteger();
    final AtomicReference<JsonObject> submitted = new AtomicReference<>();

    @BeforeEach void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("localhost",0),0);
        base = URI.create("http://localhost:" + server.getAddress().getPort() + "/");
        http = HttpClient.newHttpClient();
        checksum = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(installer));
        metadata = release("2.2.0", "sha256:" + checksum);
        server.createContext("/repos/owner/repo/releases/latest", x -> {
            byte[] data = metadata.getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(apiStatus,data.length); x.getResponseBody().write(data); x.close();
        });
        server.createContext("/owner/repo/releases/download/", x -> {
            byte[] data = x.getRequestURI().getPath().endsWith(".sha256")
                    ? (checksum + "  QuranReader-2.2.0-Setup.exe\n").getBytes(StandardCharsets.UTF_8) : installer;
            x.sendResponseHeaders(200,data.length); x.getResponseBody().write(data); x.close();
        });
        server.createContext("/submit", x -> {
            submissions.incrementAndGet();
            submitted.set(JsonParser.parseString(new String(x.getRequestBody().readAllBytes(),StandardCharsets.UTF_8)).getAsJsonObject());
            byte[] data = feedbackBody.getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(feedbackStatus,data.length); x.getResponseBody().write(data); x.close();
        });
        server.start();
    }
    @AfterEach void stop() { server.stop(0); http.close(); }
    private UpdateClient updates() { return new UpdateClient(http,"owner/repo",base,base); }
    private FeedbackClient feedback() { return new FeedbackClient(http,base.resolve("submit"),"00000000-0000-0000-0000-000000000001","2.1.0"); }
    private String release(String version, String digest) {
        return new Gson().toJson(Map.of("tag_name","v"+version,"draft",false,"prerelease",false,"assets",List.of(
                Map.of("name","QuranReader-"+version+"-Setup.exe","size",installer.length,"digest",digest,
                        "browser_download_url",base+"owner/repo/releases/download/v"+version+"/QuranReader-"+version+"-Setup.exe"),
                Map.of("name","QuranReader-"+version+"-Setup.exe.sha256",
                        "browser_download_url",base+"owner/repo/releases/download/v"+version+"/QuranReader-"+version+"-Setup.exe.sha256"))));
    }
    @Test void stableVersionsCompareNumericallyAndRejectUnsafeTags() {
        assertTrue(ReleaseVersion.parse("v2.10.0").compareTo(ReleaseVersion.parse("2.9.9"))>0);
        assertTrue(ReleaseVersion.parse("2.0.0").compareTo(ReleaseVersion.parse("2.1.0"))<0);
        for(String invalid:List.of("../2.1.0","2.1.0-beta","02.1.0","2.1","99999999999.1.0"))
            assertThrows(IllegalArgumentException.class,()->ReleaseVersion.parse(invalid));
    }
    @Test void verifiesDownloadsAndReusesVerifiedInstaller() throws Exception {
        var client=updates(); var release=client.latest().orElseThrow();
        Path file=client.download(release,temp,p->assertTrue(p>=0&&p<=1));
        assertArrayEquals(installer,Files.readAllBytes(file));
        server.stop(0);
        assertEquals(file,client.download(release,temp,p->{}));
        Files.writeString(file,"MZ tampered");
        assertThrows(IOException.class,()->UpdateClient.verify(release,file));
    }
    @Test void supportsChecksumSidecarsWhenGithubDigestIsAbsent() throws Exception {
        metadata=release("2.2.0", "");
        assertEquals(checksum,updates().latest().orElseThrow().sha256());
    }
    @Test void rejectsExternalInstallerAndMissingChecksum() {
        metadata=metadata.replace(base+"owner/repo/releases/download/", "https://untrusted.example/");
        assertThrows(IOException.class,()->updates().latest());
        metadata=release("2.2.0", "").replace(".exe.sha256", ".exe.missing");
        assertThrows(IOException.class,()->updates().latest());
    }
    @Test void missingRepositoryAndPrereleasesDoNotOfferUpdates() throws Exception {
        apiStatus=404; assertTrue(updates().latest().isEmpty());
        apiStatus=200; metadata=metadata.replace("\"prerelease\":false","\"prerelease\":true");
        assertTrue(updates().latest().isEmpty());
    }
    @Test void malformedMetadataAndServerErrorsFailClearly() {
        metadata="{}"; assertThrows(IOException.class,()->updates().latest());
        apiStatus=403; assertThrows(IOException.class,()->updates().latest());
    }
    @Test void corruptOrOversizedDownloadsNeverBecomeInstallers() throws Exception {
        var client=updates(); var release=client.latest().orElseThrow();
        installer[3]^=1;
        assertThrows(IOException.class,()->client.download(release,temp,p->{}));
        try(var files=Files.list(temp)){assertEquals(0,files.count());}
        installer=new byte[installer.length+100];
        assertThrows(IOException.class,()->client.download(release,temp,p->{}));
        try(var files=Files.list(temp)){assertEquals(0,files.count());}
    }
    @Test void directSubmissionPreservesArabicWithoutHistoryOrEmailCredentials() throws Exception {
        String message="اقتراح جديد & تحسين\n?bcc=someone@example.com # + 100%";
        feedback().submit(message);
        assertEquals(message,submitted.get().get("message").getAsString());
        assertEquals(Set.of("access_key","subject","from_name","message","app_version","botcheck"),submitted.get().keySet());
        assertEquals(1,submissions.get());
    }
    @Test void failureAndRateLimitsNeverAutomaticallyRetrySubmission() {
        feedbackStatus=429;
        assertThrows(FeedbackClient.RateLimitException.class,()->feedback().submit("Suggestion"));
        assertEquals(1,submissions.get());
        feedbackStatus=200; feedbackBody="{\"success\":false}";
        assertThrows(IOException.class,()->feedback().submit("Suggestion"));
        feedbackBody="not json"; assertThrows(IOException.class,()->feedback().submit("Suggestion"));
        assertEquals(3,submissions.get());
    }
    @Test void blankAndOversizedSuggestionsNeverReachServer() {
        assertThrows(IllegalArgumentException.class,()->feedback().submit("  "));
        assertThrows(IllegalArgumentException.class,()->feedback().submit("x".repeat(2001)));
        assertEquals(0,submissions.get());
    }
}
