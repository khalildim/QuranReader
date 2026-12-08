package org.quranreader;
import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.quranreader.data.*;
import org.quranreader.model.*;
import org.quranreader.ui.I18n;

class DataTest {
    @TempDir Path temp;
    @Test void bundledQuranIsCompleteUnmodifiedAndSequential()throws Exception{
        var q=new QuranText();assertEquals(114,q.surahs().size());
        assertEquals(6236,q.surahs().stream().mapToInt(s -> s.verses().size()).sum());
        assertEquals(286,q.surah(2).verses().size());assertEquals(6,q.surah(114).verses().size());
        assertEquals("بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ",q.surah(1).verses().getFirst().text());
    }
    @Test void arabicAndEnglishHaveTheSameTranslationKeys(){
        var ar=ResourceBundle.getBundle("i18n.messages",Locale.forLanguageTag("ar"));
        var en=ResourceBundle.getBundle("i18n.messages",Locale.ENGLISH);
        assertEquals(en.keySet(),ar.keySet());assertTrue(new I18n("ar").arabic());
        assertEquals("Play",new I18n("en").text("play"));
    }
    @Test void databaseSurvivesRestartAndKeepsReadingSeparate()throws Exception{
        Path db=temp.resolve("app.db");
        try(var store=new Store(db)){
            store.setPreference("language","ar");store.reading(2,23,false);store.reading(1,7,true);
            store.toggleBookmark(2,23);store.saveProgress("reader/r1",2,30,100,List.of(new Coverage.Span(0,10)));
        }
        try(var store=new Store(db)){
            assertEquals("ar",store.getPreference("language","en"));
            assertEquals(1,store.bookmarks().size());assertEquals(2,store.readings().size());
            var p=store.progress("reader/r1",2).orElseThrow();assertEquals(30,p.position());assertFalse(p.complete());
            assertEquals(10,p.heard());assertEquals(1,store.history().size());
        }
    }
    @Test void interruptedDownloadsReopenPaused()throws Exception{
        Path db=temp.resolve("app.db");
        try(var store=new Store(db)){store.download(new Download("reader/r1",1,"original","downloading",45,100,"path","","",""));}
        try(var store=new Store(db)){assertEquals("paused",store.download("reader/r1",1).orElseThrow().status());}
    }
    @Test void resumeLookupIsIndependentOfTheHistoryDisplayLimit()throws Exception{
        try(var store=new Store(temp.resolve("app.db"))){
            store.saveProgress("old-reader/r1",1,42,100,List.of());
            // More than the 1,000 items shown by the history screen.
            for(int n=0;n<1001;n++)store.saveProgress("reader-"+n+"/r1",1,1,100,List.of());
            assertEquals(1000,store.history().size());
            assertEquals(42,store.progress("old-reader/r1",1).orElseThrow().position());
        }
    }
    @Test void seekingToEndDoesNotMarkListenedAndCoverageIsMerged()throws Exception{
        try(var store=new Store(temp.resolve("app.db"))){
            store.saveProgress("reader/r1",1,100,100,List.of(new Coverage.Span(0,5)));
            assertFalse(store.progress("reader/r1",1).orElseThrow().complete());
            store.saveProgress("reader/r1",1,90,100,List.of(new Coverage.Span(0,90)));
            assertEquals(90,store.progress("reader/r1",1).orElseThrow().heard(),.001);
            store.saveProgress("reader/r1",1,100,100,List.of(new Coverage.Span(90,100)));
            assertTrue(store.progress("reader/r1",1).orElseThrow().complete());
        }
    }
    @Test void timingsHandleGapsOpeningsRepeatedAyahsAndBounds(){
        var timings=new Timings(List.of(new Timing(0,0,500),new Timing(1,1000,2000),new Timing(1,2500,3000),new Timing(2,3100,5000)),true);
        assertEquals(0,timings.ayahAt(.2));assertEquals(1,timings.ayahAt(1));assertEquals(0,timings.ayahAt(2.2));
        assertEquals(1,timings.ayahAt(2.6));assertEquals(2,timings.ayahAt(4));assertEquals(0,timings.ayahAt(5));
        assertEquals(3000,timings.range(1).orElseThrow().endMs());
    }
    @Test void invalidIntervalsAndRecitationPathsAreRejected(){
        assertThrows(IllegalArgumentException.class,() -> new Timing(1,100,50));
        assertThrows(IllegalArgumentException.class,() -> new Recitation("../outside","ar","en","murattal",List.of(1),false));
    }
}
