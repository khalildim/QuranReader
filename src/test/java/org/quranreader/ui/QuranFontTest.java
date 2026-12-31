package org.quranreader.ui;

import static org.junit.jupiter.api.Assertions.*;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.*;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.*;
import org.quranreader.data.QuranText;

@EnabledOnOs(OS.WINDOWS)
class QuranFontTest {
    @BeforeAll static void toolkit() throws Exception {
        var started=new CountDownLatch(1);
        try {Platform.startup(started::countDown);}catch(IllegalStateException running){Platform.runLater(started::countDown);}
        assertTrue(started.await(15,TimeUnit.SECONDS));Platform.setImplicitExit(false);
    }
    private static void fx(Runnable work) throws Exception {
        var task=new FutureTask<Void>(work,null);Platform.runLater(task);task.get(30,TimeUnit.SECONDS);
    }
    @Test void pinnedFontsCoverEveryQuranCharacterAndAyahOrnament() throws Exception {
        var hashes=Map.of(
                "UthmanicHafs_V22.ttf","aa68bffce289b4c0ebac68e90502eb69e42356abcd1603cb2b8e99c2c723f145",
                "ScheherazadeNew-Regular.ttf","794bac8dc9e83d1d620bc471ea694f5f31d0965ce8006490a79dfc51a2d283b3",
                "surah-name-v2.ttf","2d4678ef53ef76c361c32c13a9ad26317b8f8219089ab5822aafa6ed5d17502a");
        for(var entry:hashes.entrySet())try(var in=getClass().getResourceAsStream("/fonts/"+entry.getKey())) {
            assertNotNull(in);assertEquals(entry.getValue(),HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(in.readAllBytes())));
        }
        var quran=new QuranText();
        for(var face:QuranFont.values())try(var in=getClass().getResourceAsStream(face.resource())) {
            var font=java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT,in);
            for(var surah:quran.surahs())for(var ayah:surah.verses()) {
                assertEquals(-1,font.canDisplayUpTo(ayah.text()),face+" "+surah.number()+":"+ayah.ayah());
                assertEquals(-1,font.canDisplayUpTo(MushafSection.number(ayah.ayah())));
            }
        }
    }
    /** Marks of the Quran whose symbol takes up room of its own instead of sitting on a letter. */
    private static java.util.Set<String> spacingMarks(QuranFont face,QuranText quran) throws Exception {
        try(var in=QuranFontTest.class.getResourceAsStream(face.resource())) {
            var font=java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT,in).deriveFont(100f);
            var context=new java.awt.font.FontRenderContext(null,true,true);var found=new java.util.TreeSet<String>();
            quran.surahs().stream().flatMap(s->s.verses().stream()).flatMapToInt(v->v.text().codePoints()).distinct()
                    .filter(c->Character.getType(c)==Character.NON_SPACING_MARK).forEach(c->{
                        double bare=new java.awt.font.TextLayout("\u0628",font,context).getAdvance();
                        double marked=new java.awt.font.TextLayout("\u0628"+Character.toString(c),font,context).getAdvance();
                        if(marked-bare>10)found.add(Integer.toHexString(c));
                    });
            return found;
        }
    }
    @Test void offeredFontsPlaceEveryMarkOnItsLetter() throws Exception {
        var quran=new QuranText();
        for(var face:QuranFont.CHOICES)assertEquals(java.util.Set.of(),spacingMarks(face,quran),face.toString());
        assertTrue(spacingMarks(QuranFont.HAFS,quran).contains("6df"),"The check must notice the discs of the Hafs font");
        assertEquals(QuranFont.DEFAULT,QuranFont.fromId("hafs"));
    }
    @Test void selectedFontsRenderLongAyahsWithoutFallbackOrClipping() throws Exception {
        var verse=new QuranText().surah(2).verses().get(281);
        fx(()->{
            var row=new QuranVerseView();var root=new StackPane(row);new Scene(root,600,4000);
            for(var face:QuranFont.values())for(double size:new double[]{22,32,48})for(double width:new double[]{280,600}) {
                row.verse(282,verse.text(),size,face);root.resize(width,4000);root.applyCss();root.layout();
                var text=(Text)row.lookup(".quran-text");
                assertEquals(verse.text(),text.getText());assertEquals(face.family(),text.getFont().getFamily());
                assertTrue(row.prefHeight(width)>=row.renderedTextHeight()+19);
                assertTrue(text.getBoundsInParent().getMaxX()<=width,"Ayah must wrap inside its column");
            }
        });
    }
    @Test void allSurahHeadingsHaveGlyphsAndAccessibleNames() throws Exception {
        var quran=new QuranText();
        try(var in=getClass().getResourceAsStream("/fonts/surah-name-v2.ttf")) {
            var font=java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT,in);
            for(int number=1;number<=114;number++)assertTrue(font.canDisplay(SurahHeading.codePoint(number)));
        }
        assertEquals(0xE102,SurahHeading.codePoint(102));
        assertThrows(IllegalArgumentException.class,()->SurahHeading.codePoint(0));
        fx(()->{
            var label=new Label();var root=new StackPane(label);var scene=new Scene(root,320,100);
            scene.getStylesheets().add(getClass().getResource("/org/quranreader/app.css").toExternalForm());
            label.getStyleClass().add("surah-heading");
            for(var surah:quran.surahs()) {
                SurahHeading.show(label,surah,new I18n("ar"));root.applyCss();root.layout();
                var glyph=(Label)label.getGraphic();assertNotNull(glyph);
                assertEquals("surah-name-v2",glyph.getFont().getFamily(),"CSS must not override the decorative font");
                assertTrue(glyph.getWidth()>1&&glyph.getHeight()>1);
                assertTrue(glyph.getWidth()<300,"Heading should fit a compact page");
                assertTrue(label.getAccessibleText().contains(surah.name(true)));
                SurahHeading.show(label,surah,new I18n("en"));assertNull(label.getGraphic());
                assertTrue(label.getText().contains(surah.name(false)));
            }
        });
    }
}
