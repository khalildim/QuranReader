package org.quranreader;

import java.io.IOException;
import java.nio.file.*;

/** Lets a second start of the application show the window of the one already running. */
final class SingleInstance {
    private static final String REQUEST="show";
    private SingleInstance() {}

    /** Runs until interrupted. */
    static void listen(Path folder,Runnable show) {
        try(var watch=folder.getFileSystem().newWatchService()) {
            Files.createDirectories(folder);
            folder.register(watch,StandardWatchEventKinds.ENTRY_CREATE);
            Files.deleteIfExists(folder.resolve(REQUEST)); // Left over from an interrupted start.
            while(true) {
                var key=watch.take();key.pollEvents();
                if(Files.deleteIfExists(folder.resolve(REQUEST)))show.run();
                if(!key.reset())return;
            }
        } catch(InterruptedException e){Thread.currentThread().interrupt();
        } catch(IOException e){e.printStackTrace();}
    }
    /** Returns whether the running application answered. */
    static boolean requestShow(Path folder,long timeoutMillis) throws IOException {
        Files.createDirectories(folder);
        Path request=folder.resolve(REQUEST);
        Files.deleteIfExists(request);Files.createFile(request);
        long end=System.nanoTime()+timeoutMillis*1_000_000;
        try {
            while(System.nanoTime()<end){if(!Files.exists(request))return true;Thread.sleep(50);}
        } catch(InterruptedException e){Thread.currentThread().interrupt();}
        return !Files.deleteIfExists(request);
    }
}
