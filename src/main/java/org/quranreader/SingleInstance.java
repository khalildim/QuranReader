package org.quranreader;

import java.io.IOException;
import java.nio.file.*;
import java.util.UUID;

/** Lets a second start of the application show the window of the one already running. */
final class SingleInstance {
    private SingleInstance() {}

    /** Runs until interrupted. */
    static void listen(Path folder,Runnable show) {
        try(var watch=folder.getFileSystem().newWatchService()) {
            Files.createDirectories(folder);
            folder.register(watch,StandardWatchEventKinds.ENTRY_CREATE);
            while(true) {
                // Include requests sent before the listener was ready.
                try(var requests=Files.newDirectoryStream(folder,"*.show")) {
                    for(Path request:requests)try {
                        String value=Files.readString(request);
                        if(value.equals("done"))continue;
                        if(Long.parseLong(value)<System.currentTimeMillis()){Files.deleteIfExists(request);continue;}
                        show.run();
                        Files.writeString(request,"done",StandardOpenOption.WRITE,StandardOpenOption.TRUNCATE_EXISTING);
                    }catch(NoSuchFileException ignored) {
                    }catch(NumberFormatException ignored){Files.deleteIfExists(request);
                    }catch(RuntimeException failure){failure.printStackTrace();}
                }
                var key=watch.take();key.pollEvents();
                if(!key.reset())return;
            }
        } catch(InterruptedException e){Thread.currentThread().interrupt();
        } catch(IOException e){e.printStackTrace();}
    }
    /** Returns whether the running application answered. */
    static boolean requestShow(Path folder,long timeoutMillis) throws IOException {
        Files.createDirectories(folder);
        String id=UUID.randomUUID().toString();
        Path request=folder.resolve(id+".show"),pending=folder.resolve(id+".tmp");
        long end=System.nanoTime()+timeoutMillis*1_000_000;
        try {
            Files.writeString(pending,Long.toString(System.currentTimeMillis()+timeoutMillis));
            Files.move(pending,request,StandardCopyOption.ATOMIC_MOVE);
            while(System.nanoTime()<end){
                try {if(Files.readString(request).equals("done"))return true;}
                catch(NoSuchFileException ignored){return false;}
                Thread.sleep(25);
            }
            return false;
        } catch(InterruptedException e){Thread.currentThread().interrupt();return false;
        } finally {Files.deleteIfExists(pending);Files.deleteIfExists(request);}
    }
}
