package org.quranreader;

import static org.junit.jupiter.api.Assertions.*;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.quranreader.data.*;
import org.quranreader.model.*;
import org.quranreader.ui.SuggestionEmail;

class LocalLibraryAndSuggestionsTest {
    private static Recitation recitation(String code) {
        return new Recitation(code, "قارئ", "Reader", "murattal", List.of(1,2,3), true);
    }
    private static Download download(String code,int surah,String status) {
        return new Download(code,surah,"original",status,10,10,"audio.mp3","hash","","");
    }

    @Test void onlyReadersWithAtLeastOneCompletedDownloadAreOffered() {
        var a=recitation("first/r1"); var b=recitation("second/r1"); var c=recitation("third/r1");
        var files=List.of(download(a.code(),1,"ready"),download(a.code(),2,"ready"),
                download(b.code(),1,"paused"),download(c.code(),1,"failed"));
        assertEquals(List.of(a),LocalRecitations.available(List.of(a,b,c),files));
        assertEquals(List.of(1,2),LocalRecitations.surahs(a.code(),files));
        assertTrue(LocalRecitations.available(List.of(a),List.of()).isEmpty());
    }

    @Test void quickSelectionUsesCurrentLocalSurahThenRecentLocalHistoryThenFirstLocalSurah() {
        var files=List.of(download("first/r1",2,"ready"),download("first/r1",3,"ready"));
        var history=List.of(new Store.Progress("first/r1",3,10,100,10,20),
                new Store.Progress("first/r1",1,10,100,10,30));
        assertEquals(2,LocalRecitations.startingSurah("first/r1",2,files,history));
        assertEquals(3,LocalRecitations.startingSurah("first/r1",1,files,history));
        assertEquals(2,LocalRecitations.startingSurah("first/r1",1,files,List.of()));
    }

    @Test void refreshedCatalogueKeepsOfflineRecordingsAndUsesFreshMetadata() {
        var a=recitation("first/r1");var b=recitation("second/r1");var c=recitation("third/r1");
        var freshA=new Recitation(a.code(),"جديد","Updated","murattal",List.of(1),false);
        var merged=LocalRecitations.merge(List.of(freshA),List.of(a,b,c),
                List.of(download(b.code(),1,"ready"),download(c.code(),1,"paused")));
        assertEquals(List.of(freshA,b),merged);
    }

    @Test void suggestionEncodingPreservesArabicAndKeepsSpecialCharactersInsideBody() {
        String draft="اقتراح جديد & تحسين\n?bcc=someone@example.com # + 100%";
        var uri=SuggestionEmail.compose(draft);
        assertEquals("mailto",uri.getScheme());
        assertTrue(uri.toString().startsWith("mailto:khalildimassi09@gmail.com?subject="));
        assertEquals(1,uri.toString().chars().filter(c -> c=='&').count());
        String body=uri.toString().split("&body=",2)[1];
        assertEquals(draft.replace("\n","\r\n"),URLDecoder.decode(body,StandardCharsets.UTF_8));
    }

    @Test void emptyAndOversizedSuggestionsCannotBeSubmitted() {
        assertThrows(IllegalArgumentException.class,() -> SuggestionEmail.compose("  "));
        assertThrows(IllegalArgumentException.class,() -> SuggestionEmail.compose("x".repeat(2001)));
        assertNotNull(SuggestionEmail.compose("x".repeat(2000)));
    }
}
