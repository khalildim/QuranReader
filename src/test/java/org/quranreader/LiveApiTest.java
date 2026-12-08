package org.quranreader;
import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.quranreader.data.*;
import org.quranreader.net.*;

@EnabledIfSystemProperty(named="quranreader.live",matches="true")
class LiveApiTest {
    @TempDir Path temp;
    @Test void realCatalogueAudioAndTimingAgree()throws Exception{
        try(var store=new Store(temp.resolve("app.db"))){
            var api=new Mp3QuranClient(store);
            var all=api.catalogue(true);
            assertTrue(all.size()>10);
            var recitation=all.stream().filter(r -> r.code().equals("mahmoud-husary/r1")).findFirst().orElseThrow();
            var audio=DownloadManager.choose(api.files(recitation,1),"compact");
            var timings=api.timings(recitation,1,7);
            assertEquals(7,timings.entries().stream().filter(t -> t.ayah()>0).map(t -> t.ayah()).distinct().count());
            Path output=temp.resolve("001.part");
            var result=new ResumableTransfer().download(audio,output,new ResumableTransfer.Control(),(a,b)->{});
            assertTrue(result.bytes()>1000);assertEquals(64,result.hash().length());
            assertTrue(timings.entries().getLast().endMs()/1000d<=audio.duration()+1);
        }
    }
}
