package org.quranreader.net;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import org.quranreader.data.*;
import org.quranreader.model.*;

public final class DownloadManager implements AutoCloseable {
    private static final class Job {
        final ResumableTransfer.Control control=new ResumableTransfer.Control();
        volatile Future<?> future;
    }
    private final Store store;
    private final AppPaths paths;
    private final Mp3QuranClient api;
    private final QuranText quran;
    private final Consumer<Download> listener;
    private final Map<String,Job> jobs=new ConcurrentHashMap<>();
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r -> {
        var t=new Thread(r,"audio-downloads"); t.setDaemon(true); return t;
    });
    private volatile boolean closed;
    public DownloadManager(Store store,AppPaths paths,Mp3QuranClient api,QuranText quran,Consumer<Download> listener) {
        this.store=store;this.paths=paths;this.api=api;this.quran=quran;this.listener=listener;
    }
    public void enqueue(Recitation recitation,int surah,String preference) {
        if(closed||!recitation.surahs().contains(surah)) return;
        String key=recitation.code()+":"+surah;
        var existing=store.download(recitation.code(),surah);
        if(existing.filter(Download::ready).filter(d -> Files.isRegularFile(resolve(d.path()))).isPresent()) return;
        Job job=new Job();
        if(jobs.putIfAbsent(key,job)!=null) return;
        var previous=existing.orElse(new Download(recitation.code(),surah,preference,"queued",0,-1,"","","",""));
        publish(new Download(recitation.code(),surah,preference,"queued",previous.bytes(),previous.total(),"","","",""));
        job.future=worker.submit(() -> {
            try {
                job.control.check();
                var files=api.files(recitation,surah);
                AudioFile audio=choose(files,preference);
                Timings timings=audio.timingLevels().contains("ayah")
                        ?api.timings(recitation,surah,quran.surah(surah).verses().size()):Timings.EMPTY;
                job.control.check();
                String relative=recitation.directory()+"/"+String.format(Locale.ROOT,"%03d",surah)+"-"+audio.quality()+".mp3";
                Path destination=resolve(relative),partial=destination.resolveSibling(destination.getFileName()+".part");
                String timingJson=Mp3QuranClient.JSON.toJson(timings);
                var transfer=new ResumableTransfer();
                ResumableTransfer.Result result=null;
                for(int attempt=0;attempt<3;attempt++) {
                    try {
                        result=transfer.download(audio,partial,job.control,(bytes,total) ->
                                publish(new Download(recitation.code(),surah,audio.quality(),"downloading",bytes,total,
                                        relative,"","",timingJson)));
                        break;
                    } catch(IOException e) {
                        if(attempt==2) throw e;
                        job.control.check();
                        Thread.sleep(1000L*(attempt+1));
                    }
                }
                job.control.check();
                if(result==null) throw new IOException("Download did not complete");
                publish(new Download(recitation.code(),surah,audio.quality(),"verifying",result.bytes(),result.bytes(),
                        relative,result.hash(),"",timingJson));
                try {
                    Files.move(partial,destination,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                } catch(AtomicMoveNotSupportedException e) {
                    Files.move(partial,destination,StandardCopyOption.REPLACE_EXISTING);
                }
                Files.deleteIfExists(partial.resolveSibling(partial.getFileName()+".properties"));
                publish(new Download(recitation.code(),surah,audio.quality(),"ready",result.bytes(),result.bytes(),
                        relative,result.hash(),"",timingJson));
            } catch(InterruptedException e) {
                Thread.currentThread().interrupt(); setStatus(recitation.code(),surah,"paused","");
            } catch(Exception e) {
                setStatus(recitation.code(),surah,"failed",Objects.toString(e.getMessage(),"Download failed"));
            } finally { jobs.remove(key,job); }
        });
    }
    public static AudioFile choose(List<AudioFile> files,String preference)throws IOException {
        var original=files.stream().filter(f -> f.quality().equals("original")).findFirst();
        var compact=files.stream().filter(f -> f.quality().equals("mp3_64")).findFirst();
        if("compact".equals(preference)&&compact.isPresent()) {
            if(original.isPresent()&&original.get().bytes()>0&&compact.get().bytes()>0
                    &&original.get().bytes()<=compact.get().bytes()) return original.get();
            return compact.get();
        }
        return original.or(() -> compact).orElseThrow(() -> new IOException("No supported audio"));
    }
    public void pause(String code,int surah) {
        Job job=jobs.remove(code+":"+surah);
        if(job!=null) {
            job.control.cancel();
            if(job.future!=null) job.future.cancel(true);
            setStatus(code,surah,"paused","");
        }
    }
    public void pauseAll() {
        for(var d:store.downloads()) if(jobs.containsKey(d.key())) pause(d.code(),d.surah());
    }
    public void remove(String code,int surah) {
        pause(code,surah);
        worker.execute(() -> {
            try {
                // All candidate paths are derived from a validated recitation code and surah number.
                if(!code.matches("[a-z0-9-]+/r[0-9]+")||surah<1||surah>114) throw new IOException("Invalid download identity");
                for(String quality:List.of("original","mp3_64")) {
                    Path audio=resolve(code.replace('/','_')+"/"+String.format(Locale.ROOT,"%03d",surah)+"-"+quality+".mp3");
                    Files.deleteIfExists(audio);
                    Files.deleteIfExists(audio.resolveSibling(audio.getFileName()+".part"));
                    Files.deleteIfExists(audio.resolveSibling(audio.getFileName()+".part.properties"));
                }
                store.removeDownload(code,surah);
                listener.accept(new Download(code,surah,"","removed",0,0,"","","",""));
            } catch(IOException e) { setStatus(code,surah,"failed",e.getMessage()); }
        });
    }
    public Path resolve(String relative) {
        Path result=paths.audio().resolve(relative).normalize();
        if(!result.startsWith(paths.audio())||relative.isBlank()) throw new IllegalArgumentException("Invalid audio path");
        return result;
    }
    private void setStatus(String code,int surah,String status,String error) {
        store.download(code,surah).ifPresent(d -> publish(new Download(d.code(),d.surah(),d.quality(),status,
                d.bytes(),d.total(),d.path(),d.hash(),error,d.timingsJson())));
    }
    private void publish(Download d) { store.download(d); listener.accept(d); }
    @Override public void close() {
        closed=true;pauseAll();worker.shutdownNow();
        try { worker.awaitTermination(5,TimeUnit.SECONDS); }
        catch(InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
