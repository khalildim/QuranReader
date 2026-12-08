package org.quranreader.net;

import java.io.*;
import java.net.http.*;
import java.nio.file.*;
import java.security.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;
import java.util.regex.Pattern;
import org.quranreader.model.AudioFile;

/** Writes only to a .part file; verified files are atomically promoted by the queue. */
public final class ResumableTransfer {
    public static final class Control {
        private final AtomicBoolean cancelled=new AtomicBoolean();
        private volatile InputStream stream;
        public void cancel() {
            cancelled.set(true);
            InputStream current=stream;
            if(current!=null) try { current.close(); } catch(IOException ignored) { }
        }
        public void check() throws InterruptedException {
            if(cancelled.get()||Thread.currentThread().isInterrupted()) throw new InterruptedException("Download paused");
        }
    }
    public record Result(long bytes,String hash) { }
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL).build();
    public Result download(AudioFile file,Path partial,Control control,BiConsumer<Long,Long> progress)
            throws IOException,InterruptedException {
        Files.createDirectories(partial.getParent());
        Path metadata=partial.resolveSibling(partial.getFileName()+".properties");
        Properties saved=new Properties();
        if(Files.exists(metadata)) try(var in=Files.newInputStream(metadata)) { saved.load(in); }
        long existing=Files.exists(partial)?Files.size(partial):0;
        String validator=saved.getProperty("validator","");
        if(!file.url().toString().equals(saved.getProperty("url"))||validator.isEmpty()) existing=0;
        control.check();
        var request=HttpRequest.newBuilder(file.url()).timeout(Duration.ofSeconds(30))
                .header("User-Agent","QuranReader/2.0").header("Accept-Encoding","identity");
        if(existing>0) request.header("Range","bytes="+existing+"-").header("If-Range",validator);
        var response=http.send(request.GET().build(),HttpResponse.BodyHandlers.ofInputStream());
        control.stream=response.body();
        try(var input=response.body()) {
            int status=response.statusCode();
            if(status==416 && existing>0) {
                Files.deleteIfExists(metadata);
                throw new IOException("The partial file is stale. Resume again to restart this download.");
            }
            if(status!=200&&status!=206) throw new IOException("Audio server returned HTTP "+status);
            long total;
            if(status==206) {
                var match=Pattern.compile("bytes (\\d+)-(\\d+)/(\\d+)").matcher(
                        response.headers().firstValue("Content-Range").orElse(""));
                if(!match.matches()||Long.parseLong(match.group(1))!=existing)
                    throw new IOException("Invalid download range.");
                total=Long.parseLong(match.group(3));
                if(Long.parseLong(match.group(2))>=total) throw new IOException("Invalid range size.");
            } else {
                existing=0;
                total=response.headers().firstValueAsLong("Content-Length").orElse(file.bytes());
            }
            if(file.bytes()>0&&total>0&&file.bytes()!=total) throw new IOException("Audio size changed.");
            long needed=total>0?Math.max(0,total-existing):64L*1024*1024;
            if(Files.getFileStore(partial.getParent()).getUsableSpace()<needed+16L*1024*1024)
                throw new IOException("Not enough free disk space.");
            String tag=response.headers().firstValue("ETag").filter(v -> !v.startsWith("W/"))
                    .orElse(response.headers().firstValue("Last-Modified").orElse(""));
            saved.setProperty("url",file.url().toString()); saved.setProperty("validator",tag);
            try(var out=Files.newOutputStream(metadata)) { saved.store(out,"Resume validation"); }
            AtomicLong lastRead=new AtomicLong(System.nanoTime());
            var watchdog=Executors.newSingleThreadScheduledExecutor(r -> {var t=new Thread(r,"audio-timeout");t.setDaemon(true);return t;});
            watchdog.scheduleAtFixedRate(() -> {
                if(System.nanoTime()-lastRead.get()>Duration.ofSeconds(30).toNanos())
                    try { input.close(); } catch(IOException ignored) { }
            },5,5,TimeUnit.SECONDS);
            long count=existing;
            try(var output=Files.newOutputStream(partial,StandardOpenOption.CREATE,StandardOpenOption.WRITE,
                    existing>0?StandardOpenOption.APPEND:StandardOpenOption.TRUNCATE_EXISTING)) {
                byte[] buffer=new byte[64*1024]; int n; long lastReport=0;
                while((n=input.read(buffer))!=-1) {
                    control.check(); lastRead.set(System.nanoTime());
                    output.write(buffer,0,n); count+=n;
                    if(System.nanoTime()-lastReport>150_000_000) {
                        progress.accept(count,total); lastReport=System.nanoTime();
                    }
                }
            } finally { watchdog.shutdownNow(); }
            control.check();
            if(count==0||(total>0&&count!=total)) throw new IOException("Incomplete audio download.");
            // Recognize an MP3 header; an HTML error page must never become a playable download.
            try(var in=Files.newInputStream(partial)) {
                byte[] header=in.readNBytes(3);
                boolean id3=header.length==3&&header[0]=='I'&&header[1]=='D'&&header[2]=='3';
                boolean frame=header.length>=2&&(header[0]&255)==255&&(header[1]&224)==224;
                if(!id3&&!frame) { Files.deleteIfExists(metadata); throw new IOException("The server did not return an MP3."); }
            }
            String hash=hash(partial);
            if(file.sha256()!=null&&!file.sha256().equalsIgnoreCase(hash)) {
                Files.deleteIfExists(metadata);
                throw new IOException("Audio checksum mismatch. Retry to download a fresh copy.");
            }
            progress.accept(count,count);
            return new Result(count,hash);
        } catch(IOException e) { control.check(); throw e; }
        finally { control.stream=null; }
    }
    public static String hash(Path path)throws IOException {
        try {
            var digest=MessageDigest.getInstance("SHA-256");
            try(var in=Files.newInputStream(path)) {
                byte[] b=new byte[64*1024]; int n;
                while((n=in.read(b))!=-1) digest.update(b,0,n);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch(NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
