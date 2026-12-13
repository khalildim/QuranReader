package org.quranreader;

import static org.junit.jupiter.api.Assertions.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.net.*;
import java.net.http.HttpClient;
import java.nio.file.Path;
import com.sun.net.httpserver.HttpServer;
import javafx.application.Platform;
import javafx.geometry.NodeOrientation;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Font;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.*;
import org.junit.jupiter.api.io.TempDir;
import org.quranreader.data.QuranText;
import org.quranreader.data.TafsirText;
import org.quranreader.data.Store;
import org.quranreader.net.FeedbackClient;
import org.quranreader.ui.*;

@EnabledOnOs(OS.WINDOWS)
class ReaderLayoutTest {
    @TempDir Path temp;
    @BeforeAll static void toolkit() throws Exception {
        CountDownLatch started=new CountDownLatch(1);
        Platform.startup(()->{Platform.setImplicitExit(false);started.countDown();});
        assertTrue(started.await(15,TimeUnit.SECONDS));
    }
    private static void fx(Runnable work) throws Exception {
        FutureTask<Void> task=new FutureTask<>(work,null); Platform.runLater(task); task.get(20,TimeUnit.SECONDS);
    }
    @Test void switchingLanguageDuringSubmissionKeepsOneRequestAndClearsDeliveredDraft() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("localhost",0),0);
        var received=new CountDownLatch(1);var respond=new CountDownLatch(1);var finished=new CountDownLatch(1);
        var submissions=new AtomicInteger();
        server.createContext("/submit",exchange->{
            submissions.incrementAndGet();exchange.getRequestBody().readAllBytes();received.countDown();
            try { respond.await(10,TimeUnit.SECONDS); } catch(InterruptedException e){Thread.currentThread().interrupt();}
            byte[] body="{\"success\":true}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200,body.length);exchange.getResponseBody().write(body);exchange.close();
        });
        server.start();
        var controller=new AtomicReference<FeedbackController>();
        var pane=new AtomicReference<SuggestionsPane>();
        try(var store=new Store(temp.resolve("feedback.db"));var io=Executors.newVirtualThreadPerTaskExecutor();var http=HttpClient.newHttpClient()) {
            fx(()->{
                var client=new FeedbackClient(http,URI.create("http://localhost:"+server.getAddress().getPort()+"/submit"),
                        "00000000-0000-0000-0000-000000000001","2.1.0");
                controller.set(new FeedbackController(store,client,io));
                controller.get().draftProperty().set("اقتراح محفوظ");
                pane.set(new SuggestionsPane(new I18n("ar"),controller.get()));
                controller.get().statusProperty().addListener((o,old,value)->{if(value.equals("suggestionSent"))finished.countDown();});
                controller.get().submit();
            });
            assertTrue(received.await(10,TimeUnit.SECONDS));
            fx(()->{
                pane.get().close();pane.set(new SuggestionsPane(new I18n("en"),controller.get()));
                assertTrue(((Button)pane.get().lookup("#suggestion-send")).isDisabled());
                controller.get().submit();
                assertEquals("اقتراح محفوظ",controller.get().draftProperty().get());
            });
            respond.countDown();assertTrue(finished.await(10,TimeUnit.SECONDS));
            fx(()->{
                assertEquals("",((TextArea)pane.get().lookup("#suggestion-message")).getText());
                assertEquals("",store.getPreference("suggestionDraft","missing"));
                pane.get().close();controller.get().close();
            });
            assertEquals(1,submissions.get());
        } finally { respond.countDown();server.stop(0); }
    }
    @Test void longestAyahGrowsAtNarrowWidthsAndLargeFontsWithoutClipping() throws Exception {
        var quran=new QuranText();
        fx(()->{
            Font.loadFont(getClass().getResourceAsStream("/fonts/AmiriQuran-Regular.ttf"),32);
            var verse=quran.surah(2).verses().get(281);
            var row=new QuranVerseView(); var root=new StackPane(row); new Scene(root);
            double wideHeight=0;
            for(double font: new double[]{22,32,48}) {
                row.verse(282,verse.text(),font); root.applyCss();
                for(double width: new double[]{1300,700,400}) {
                    double required=row.prefHeight(width);
                    row.resize(width,required); row.layout();
                    assertTrue(row.getHeight()>=row.renderedTextHeight()+20,"Entire Arabic text including diacritics must fit");
                    if(width==1300)wideHeight=required;
                    else assertTrue(required>wideHeight,"Narrow rows must expand vertically");
                }
            }
        });
    }
    @Test void offlineTafsirWrapsAndNavigatesWithoutChangingItsTextInEitherLanguageOrTheme() throws Exception {
        var quran=new QuranText();var tafsir=new TafsirText(quran);
        fx(()->{
            for(String language:new String[]{"ar","en"})for(boolean dark:new boolean[]{false,true}) {
                var selected=new AtomicInteger(282);var link=new AtomicReference<String>();
                var pane=new TafsirPane(new I18n(language),tafsir,quran.surah(2),282,48,selected::set,link::set);
                var root=new StackPane(pane);var scene=new Scene(root,800,650);
                scene.getStylesheets().add(getClass().getResource("/org/quranreader/app.css").toExternalForm());
                if(dark)root.getStyleClass().add("dark");
                double wide=0;
                for(double width:new double[]{800,420}) {
                    root.resize(width,650);root.applyCss();root.layout();
                    var text=(Label)pane.lookup("#tafsir-text");
                    assertEquals(tafsir.entry(2,282).text(),text.getText());
                    assertTrue(text.getWidth()<width,"Tafsir must fit horizontally");
                    assertTrue(text.getHeight()>=text.prefHeight(text.getWidth())-1,"Full explanation must fit its scrollable content");
                    if(width==800)wide=text.getHeight();else assertTrue(text.getHeight()>wide,"Narrow text must wrap to more lines");
                }
                var verseSection=(TitledPane)pane.lookup("#tafsir-verse-section");
                assertFalse(verseSection.isExpanded(),"Show the explanation immediately, even for long ayahs");
                verseSection.setExpanded(true);root.applyCss();root.layout();
                var verse=(Label)pane.lookup("#tafsir-verse");
                assertEquals(quran.surah(2).verses().get(281).text(),verse.getText());
                assertTrue(verse.getHeight()>=verse.prefHeight(verse.getWidth())-1,"Expanded ayah must not clip");
                ((Button)pane.lookup("#tafsir-next")).fire();assertEquals(283,selected.get());
                assertEquals(tafsir.entry(2,283).text(),((Label)pane.lookup("#tafsir-text")).getText());
                ((Button)pane.lookup("#tafsir-previous")).fire();assertEquals(282,selected.get());
                var edge=new TafsirPane(new I18n(language),tafsir,quran.surah(114),1,32,selected::set,link::set);
                root.getChildren().setAll(edge);root.applyCss();root.layout();
                assertTrue(((Button)edge.lookup("#tafsir-previous")).isDisabled());
                for(int n=2;n<=6;n++)((Button)edge.lookup("#tafsir-next")).fire();
                assertTrue(((Button)edge.lookup("#tafsir-next")).isDisabled());assertEquals(6,selected.get());
                assertEquals(tafsir.entry(114,6).text(),((Label)edge.lookup("#tafsir-text")).getText());
            }
        });
    }
    @Test void actualVirtualizedReaderAllocatesFullHeightAfterResizeAndFontChanges() throws Exception {
        var quran=new QuranText();
        fx(()->{
            var player=new SurahPlayer();
            var requestedTafsir=new AtomicReference<String>();
            var actions=new ReaderPane.Actions(){
                public void download(){} public void previous(){} public void next(){}
                public void reading(int s,int a){} public void bookmark(int s,int a){}
                public void markRead(int s){} public void setting(String k,String v){}
                public void tafsir(int s,int a){requestedTafsir.set(s+":"+a);}
            };
            var reader=new ReaderPane(new I18n("ar"),player,actions,32,true,1);
            var root=new StackPane(reader);root.getStyleClass().add("app-root");
            root.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
            var scene=new Scene(root,900,900);
            scene.getStylesheets().add(getClass().getResource("/org/quranreader/app.css").toExternalForm());
            reader.show(quran.surah(2),"Test",282);
            ((Button)reader.lookup("#open-tafsir")).fire();assertEquals("2:282",requestedTafsir.get());
            root.applyCss();root.layout();
            var list=(ListView<?>)reader.lookup("#verse-list");
            for(double font:new double[]{32,48})for(double width:new double[]{1400,600,900}) {
                reader.fontSize(font);root.resize(width,1000);root.applyCss();root.layout();
                list.scrollTo(281);root.layout();list.layout();
                var cell=list.lookupAll(".list-cell").stream().filter(n->n instanceof ListCell<?> c
                        && c.getItem() instanceof QuranText.Verse v && v.ayah()==282)
                        .map(n->(ListCell<?>)n).findFirst().orElseThrow();
                var row=(QuranVerseView)cell.getGraphic();row.layout();
                assertTrue(row.getHeight()>=row.renderedTextHeight()+19,
                        "Row clips at font "+font+", width "+width+": "+row.getHeight()+" vs "+row.renderedTextHeight());
                assertTrue(cell.getHeight()>=row.getHeight()+cell.getInsets().getTop()+cell.getInsets().getBottom()-1,
                        "Virtualized cell must contain its complete row");
            }
            player.close();
        });
    }
}
