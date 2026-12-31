package org.quranreader.data;

import java.util.concurrent.*;
import java.util.function.Consumer;

/** Ordered durable snapshots, written off the UI thread and drained before the database closes. */
public final class SnapshotWriter implements AutoCloseable, Consumer<String> {
    private final ExecutorService worker=Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("adhkar-save").factory());
    private final Consumer<String> write;
    private final Consumer<RuntimeException> failed;
    private volatile RuntimeException lastFailure;

    public SnapshotWriter(Consumer<String> write,Consumer<RuntimeException> failed){this.write=write;this.failed=failed;}
    @Override public void accept(String snapshot) {
        worker.execute(()->{
            try {write.accept(snapshot);lastFailure=null;}
            catch(RuntimeException failure){lastFailure=failure;failed.accept(failure);}
        });
    }
    /** A later successful complete snapshot supersedes an earlier failed write. */
    @Override public void close() {
        worker.close();
        if(lastFailure!=null)throw new IllegalStateException("Adhkar progress could not be saved",lastFailure);
    }
}
