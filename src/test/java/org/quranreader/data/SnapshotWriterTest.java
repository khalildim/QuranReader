package org.quranreader.data;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SnapshotWriterTest {
    @TempDir Path temp;
    @Test void acceptsWithoutWaitingForDiskAndDrainsInOrderOnClose() throws Exception {
        var entered=new CountDownLatch(1);var release=new CountDownLatch(1);var saved=new ArrayList<String>();
        var writer=new SnapshotWriter(value->{
            entered.countDown();
            try {release.await();}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}
            saved.add(value);
        },failure->fail(failure));
        try {
            writer.accept("first");assertTrue(entered.await(2,TimeUnit.SECONDS));
            writer.accept("second");writer.accept("third");
            assertTrue(saved.isEmpty(),"Submitting must not wait for a blocked write");
        } finally {release.countDown();writer.close();}
        assertEquals(List.of("first","second","third"),saved);
    }
    @Test void reportsFailuresAndAllowsALaterCompleteSnapshotToRecover() {
        var failures=new AtomicInteger();var saved=new ArrayList<String>();
        var writer=new SnapshotWriter(value->{if(value.equals("bad"))throw new IllegalStateException("disk");saved.add(value);},e->failures.incrementAndGet());
        writer.accept("bad");writer.accept("complete");writer.close();
        assertEquals(1,failures.get());assertEquals(List.of("complete"),saved);
        var broken=new SnapshotWriter(value->{throw new IllegalStateException("disk");},e->{});
        broken.accept("last");assertThrows(IllegalStateException.class,broken::close);
    }
    @Test void partialCountsPersistBeforeTheDatabaseCloses() throws Exception {
        Path file=temp.resolve("counts.db");var quran=new QuranText();
        try(var store=new Store(file)) {
            try(var writer=new SnapshotWriter(value->store.setPreference(Adhkar.KEY,value),e->fail(e))) {
                var adhkar=new Adhkar(store,quran,writer);var dhikr=adhkar.entries(Adhkar.Period.DAY).getFirst();
                for(int i=0;i<60;i++)adhkar.recite(dhikr);
                assertEquals(60,adhkar.count(dhikr));
            }
        }
        try(var store=new Store(file)) {
            var reopened=new Adhkar(store,quran);assertEquals(60,reopened.count(reopened.entries(Adhkar.Period.DAY).getFirst()));
        }
    }
}
