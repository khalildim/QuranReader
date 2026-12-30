package org.quranreader;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import java.util.Optional;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BackgroundTest {
    @TempDir Path temp;
    @Test void taskManagerApprovalIsRespected() {
        assertTrue(WindowsStartup.approved(""));
        for(String state:new String[]{"02","06"})assertTrue(WindowsStartup.approved("\"QuranReader\"=hex:"+state+",00,00,00"));
        for(String state:new String[]{"03","07"})assertFalse(WindowsStartup.approved("\"QuranReader\"=hex:"+state+",00,00,00"));
        assertTrue(WindowsStartup.approved("\"OtherApp\"=hex:03,00,00,00"));
    }
    @Test void requestsBeforeListenerStartupWaitForHandling() throws Exception {
        var entered=new CountDownLatch(1);var finish=new CountDownLatch(1);
        try(var executor=Executors.newVirtualThreadPerTaskExecutor()) {
            var request=executor.submit(()->SingleInstance.requestShow(temp,5000));
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(2);
            boolean ready=false;
            while(!ready&&System.nanoTime()<deadline){
                try(var files=Files.list(temp)){ready=files.anyMatch(p->p.toString().endsWith(".show"));}
                if(!ready)Thread.sleep(10);
            }
            assertTrue(ready);
            var listener=Thread.ofVirtual().start(()->SingleInstance.listen(temp,()->{
                entered.countDown();try {finish.await();}catch(InterruptedException e){Thread.currentThread().interrupt();}
            }));
            try {
                assertTrue(entered.await(2,TimeUnit.SECONDS));assertFalse(request.isDone());
                finish.countDown();assertTrue(request.get(2,TimeUnit.SECONDS));
            }finally{finish.countDown();listener.interrupt();listener.join(2000);}
        }
    }
    @Test void startupEntryKeepsQuotesSpacesAndArabicNames() {
        String path="C:\\Users\\خليل أحمد\\Programs\\QuranReader\\QuranReader.exe";
        var command=WindowsStartup.command(WindowsStartup.registryFile(path,true));
        assertEquals(Optional.of("\""+path+"\" --background"),command);
        assertEquals(Optional.of(path),WindowsStartup.executable(command.orElseThrow()));
        assertEquals(Optional.empty(),WindowsStartup.command(WindowsStartup.registryFile(path,false)));
        assertEquals(Optional.empty(),WindowsStartup.command("\"QuranReaderOther\"=\"x\"\r\n"));
        assertFalse(new WindowsStartup(null).supported());
    }
    @Test void secondStartShowsTheRunningWindow() throws Exception {
        assertFalse(SingleInstance.requestShow(temp,150),"No answer when nothing is listening");
        try(var files=Files.list(temp)){assertEquals(0,files.count());}
        var shown=new Semaphore(0);
        var listener=Thread.ofVirtual().start(()->SingleInstance.listen(temp,shown::release));
        Thread.sleep(300);
        for(int i=0;i<2;i++) {
            assertTrue(SingleInstance.requestShow(temp,5000));
            assertTrue(shown.tryAcquire(2,TimeUnit.SECONDS));
        }
        listener.interrupt();listener.join(3000);assertFalse(listener.isAlive());
    }
}
