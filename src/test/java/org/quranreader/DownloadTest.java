package org.quranreader;

import static org.junit.jupiter.api.Assertions.*;
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.quranreader.model.AudioFile;
import org.quranreader.net.*;

class DownloadTest {
    @TempDir Path temp;
    HttpServer server;
    byte[] content=new byte[300_000];
    volatile String rangeSeen;
    volatile boolean ignoreRange,badRange,html;
    @BeforeEach void start()throws Exception {
        new Random(12).nextBytes(content);content[0]='I';content[1]='D';content[2]='3';
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/audio",this::serve);server.start();
    }
    @AfterEach void stop(){server.stop(0);}
    void serve(HttpExchange exchange)throws IOException{
        byte[] body=html?"<html>Error</html>".getBytes():content;
        rangeSeen=exchange.getRequestHeaders().getFirst("Range");int offset=0;
        if(rangeSeen!=null&&!ignoreRange)offset=Integer.parseInt(rangeSeen.substring(6,rangeSeen.length()-1));
        exchange.getResponseHeaders().set("ETag","\"test-v1\"");
        if(offset>0)exchange.getResponseHeaders().set("Content-Range","bytes "+(badRange?0:offset)+"-"+(body.length-1)+"/"+body.length);
        exchange.sendResponseHeaders(offset>0?206:200,body.length-offset);
        try(var out=exchange.getResponseBody()){out.write(body,offset,body.length-offset);}catch(IOException ignored){}
    }
    AudioFile file(String checksum){
        return new AudioFile("original",URI.create("http://127.0.0.1:"+server.getAddress().getPort()+"/audio"),html?-1:content.length,checksum,60,List.of());
    }
    String hash()throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));}
    void partial(Path path,int length)throws Exception{
        Files.write(path,Arrays.copyOf(content,length));
        var props=new Properties();props.setProperty("url",file(null).url().toString());props.setProperty("validator","\"test-v1\"");
        try(var out=Files.newOutputStream(path.resolveSibling(path.getFileName()+".properties"))){props.store(out,"");}
    }
    @Test void completeDownloadChecksHash()throws Exception{
        Path p=temp.resolve("001.part");var result=new ResumableTransfer().download(file(hash()),p,new ResumableTransfer.Control(),(a,b)->{});
        assertArrayEquals(content,Files.readAllBytes(p));assertEquals(hash(),result.hash());
    }
    @Test void interruptedFileResumesAtTheCorrectByte()throws Exception{
        Path p=temp.resolve("001.part");partial(p,12000);
        new ResumableTransfer().download(file(hash()),p,new ResumableTransfer.Control(),(a,b)->{});
        assertEquals("bytes=12000-",rangeSeen);assertArrayEquals(content,Files.readAllBytes(p));
    }
    @Test void serverIgnoringRangeRestartsInsteadOfAppending()throws Exception{
        Path p=temp.resolve("001.part");partial(p,12000);ignoreRange=true;
        new ResumableTransfer().download(file(hash()),p,new ResumableTransfer.Control(),(a,b)->{});
        assertArrayEquals(content,Files.readAllBytes(p));
    }
    @Test void invalidRangeIsRejectedWithoutAppending()throws Exception{
        Path p=temp.resolve("001.part");partial(p,12000);badRange=true;
        assertThrows(IOException.class,() -> new ResumableTransfer().download(file(null),p,new ResumableTransfer.Control(),(a,b)->{}));
        assertEquals(12000,Files.size(p));
    }
    @Test void htmlResponseCannotBecomePlayableAudio(){
        html=true;
        assertThrows(IOException.class,() -> new ResumableTransfer().download(file(null),temp.resolve("001.part"),new ResumableTransfer.Control(),(a,b)->{}));
    }
    @Test void corruptChecksumIsRejectedAndResumeValidatorRemoved(){
        Path p=temp.resolve("001.part");
        assertThrows(IOException.class,() -> new ResumableTransfer().download(file("0".repeat(64)),p,new ResumableTransfer.Control(),(a,b)->{}));
        assertFalse(Files.exists(p.resolveSibling("001.part.properties")));
    }
    @Test void pauseKeepsPartialDataAndResumeCompletes()throws Exception{
        Path p=temp.resolve("001.part");var control=new ResumableTransfer.Control();
        assertThrows(InterruptedException.class,() -> new ResumableTransfer().download(file(null),p,control,(a,b)->control.cancel()));
        long saved=Files.size(p);assertTrue(saved>0&&saved<content.length);
        new ResumableTransfer().download(file(hash()),p,new ResumableTransfer.Control(),(a,b)->{});
        assertEquals("bytes="+saved+"-",rangeSeen);assertArrayEquals(content,Files.readAllBytes(p));
    }
    @Test void qualitySelectionUsesActualAvailableFiles()throws Exception{
        AudioFile original=new AudioFile("original",file(null).url(),1000,null,1,List.of());
        AudioFile compact=new AudioFile("mp3_64",file(null).url(),2000,null,1,List.of());
        assertEquals(original,DownloadManager.choose(List.of(original,compact),"compact"));
        assertEquals(original,DownloadManager.choose(List.of(original),"compact"));
    }
}
