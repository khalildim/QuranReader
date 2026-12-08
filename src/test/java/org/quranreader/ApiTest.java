package org.quranreader;
import static org.junit.jupiter.api.Assertions.*;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.nio.file.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.quranreader.data.*;
import org.quranreader.net.*;

class ApiTest {
    @TempDir Path temp;
    @Test void etagCacheRevalidationAndOfflineReuse()throws Exception{
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        AtomicInteger hits=new AtomicInteger();
        server.createContext("/v4/test",e -> {
            hits.incrementAndGet();
            if("\"v1\"".equals(e.getRequestHeaders().getFirst("If-None-Match"))){e.sendResponseHeaders(304,-1);e.close();return;}
            byte[] body="{\"data\":{\"number\":1}}".getBytes();
            e.getResponseHeaders().set("ETag","\"v1\"");e.sendResponseHeaders(200,body.length);
            try(var out=e.getResponseBody()){out.write(body);}
        });
        server.start();
        try(var store=new Store(temp.resolve("app.db"))){
            var api=new Mp3QuranClient(store,URI.create("http://127.0.0.1:"+server.getAddress().getPort()));
            assertEquals(1,api.get("/v4/test",0).getAsJsonObject("data").get("number").getAsInt());
            api.get("/v4/test",0);assertEquals(2,hits.get());
            server.stop(0);
            api.get("/v4/test",60_000);assertEquals(2,hits.get());
        }finally{server.stop(0);}
    }
}
