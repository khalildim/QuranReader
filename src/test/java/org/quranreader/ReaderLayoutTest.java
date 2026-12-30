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
import org.quranreader.data.DuaLibrary;
import org.quranreader.model.Download;
import org.quranreader.model.Recitation;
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
    private static void settleResponsiveLayout(StackPane root) {
        // A resize first assigns child bounds. Their listeners then change managed
        // controls and CSS, which JavaFX normally lays out on subsequent pulses.
        // These offscreen scenes need those passes explicitly before measuring.
        for(int pass=0;pass<4;pass++){root.applyCss();root.layout();}
    }
    @Test void compactReaderKeepsAUsefulViewportAndEveryPageReachable() throws Exception {
        var quran=new QuranText();
        fx(()->{
            for(String language:new String[]{"ar","en"}) {
                var player=new SurahPlayer();
                try {
                    var i18n=new I18n(language);
                    var actions=new ReaderPane.Actions(){
                        public void download(){} public void previous(){} public void next(){}
                        public void reading(int s,int a){} public void bookmark(int s,int a){}
                        public void markRead(int s){} public void setting(String k,String v){} public void tafsir(int s,int a){}
                    };
                    var reader=new ReaderPane(i18n,player,actions,48,true,1);
                    var tabs=new TabPane();tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
                    for(String key:new String[]{"read","library","history","bookmarks","settings","duas"})
                        tabs.getTabs().add(new Tab(i18n.text(key),key.equals("read")?reader:new StackPane()));
                    var adaptive=new AdaptiveTabs(tabs,i18n);var root=new StackPane(adaptive);
                    root.setNodeOrientation(i18n.arabic()?NodeOrientation.RIGHT_TO_LEFT:NodeOrientation.LEFT_TO_RIGHT);
                    var scene=new Scene(root,690,490);
                    scene.getStylesheets().add(getClass().getResource("/org/quranreader/app.css").toExternalForm());
                    reader.show(quran.surah(2),"Test",282);settleResponsiveLayout(root);
                    var list=(ListView<?>)reader.lookup("#verse-list");
                    double initialViewport=list.getHeight();
                    assertTrue(list.getHeight()>=230,"Compact reader must retain space for several lines of Quran: "+list.getHeight());
                    assertTrue(reader.lookup("#reading-options").isVisible());
                    assertTrue(reader.lookup("#play").isVisible());
                    assertSame(reader,adaptive.getCenter());assertNull(tabs.getParent());
                    var pages=((javafx.scene.layout.HBox)adaptive.lookup("#page-bar")).getChildren().stream().map(n->(ToggleButton)n).toList();
                    assertEquals(6,pages.size());
                    pages.get(5).fire();assertEquals(5,tabs.getSelectionModel().getSelectedIndex());
                    assertSame(reader,tabs.getTabs().getFirst().getContent(),"Switching pages must restore the original reader instance");
                    tabs.getSelectionModel().select(4);assertTrue(pages.get(4).isSelected());
                    pages.get(4).fire();assertTrue(pages.get(4).isSelected(),"The current page must stay marked");
                    tabs.getSelectionModel().selectFirst();
                    root.resize(1200,1000);settleResponsiveLayout(root);
                    assertFalse(reader.lookup("#reading-options").isVisible());
                    assertSame(tabs,adaptive.getCenter());assertSame(reader,tabs.getTabs().getFirst().getContent());
                    assertTrue(tabs.lookup(".tab-header-area").getBoundsInParent().getHeight()>20);
                    root.resize(690,490);settleResponsiveLayout(root);
                    assertSame(reader,adaptive.getCenter());assertNull(tabs.getParent());
                    assertTrue(list.getHeight()>=230,"Reader viewport after shrinking: "+list.getHeight());
                    assertEquals(initialViewport,list.getHeight(),1,"Resizing back must recover the original reading area");
                    assertEquals(281,list.getSelectionModel().getSelectedIndex());
                } finally {player.close();}
            }
        });
    }
    @Test void narrowDuaFormWrapsAndScrollsWithoutCrushingItsList() throws Exception {
        try(var store=new Store(temp.resolve("small-duas.db"))) {
            var library=new DuaLibrary(store,new QuranText());
            fx(()->{
                for(String language:new String[]{"ar","en"}) {
                    var popup=new DuaPopup(){public void show(Content c){}public void hide(){}public void close(){}};
                    var controller=new DuaController(library,AdhkarTest.at(store,"12:00"),popup,DuaController.timer(),()->new I18n(language),()->false);
                    var pane=new DuasPane(new I18n(language),controller);
                    try {
                        var root=new StackPane(pane);root.setNodeOrientation(language.equals("ar")?NodeOrientation.RIGHT_TO_LEFT:NodeOrientation.LEFT_TO_RIGHT);
                        var scene=new Scene(root,1000,600);
                        scene.getStylesheets().add(getClass().getResource("/org/quranreader/app.css").toExternalForm());
                        settleResponsiveLayout(root);
                        var list=(ListView<?>)pane.lookup("#dua-list");
                        assertTrue(list.localToScene(list.getBoundsInLocal()).getMinY()<230,"Dua controls should leave room for the list");
                        assertFalse(pane.lookup("#dua-status").isManaged(),"Empty status should not reserve space");
                        assertFalse(((TitledPane)pane.lookup("#dua-help")).isExpanded());
                        var imports=(MenuButton)pane.lookup("#dua-import");
                        assertEquals(2,imports.getItems().size());
                        for(String id:new String[]{"quran-3-8","hadith-islamonline-1"}) {
                            var entry=library.state().entries().stream().filter(e->e.id().equals(id)).findFirst().orElseThrow();
                            library.remove(entry.id());
                        }
                        imports.getItems().forEach(MenuItem::fire);
                        assertEquals(77,library.state().entries().size(),"Both imports must remain usable from the compact menu");
                        root.resize(500,380);settleResponsiveLayout(root);
                        assertTrue(list.getHeight()>=299,"The form must scroll instead of squeezing the dua list");
                        assertTrue(pane.getContent().getLayoutBounds().getWidth()<=pane.getViewportBounds().getWidth()+1);
                        assertTrue(pane.getContent().getLayoutBounds().getHeight()>pane.getViewportBounds().getHeight());
                        pane.setVvalue(1);root.layout();
                        var bounds=pane.getContent().localToScene(pane.getContent().getBoundsInLocal());
                        var viewport=pane.lookup(".viewport");
                        var visible=viewport.localToScene(viewport.getBoundsInLocal());
                        assertTrue(bounds.getMaxY()<=visible.getMaxY()+2,"The final form text must be reachable by scrolling");
                    } finally {pane.close();controller.close();}
                }
            });
        }
    }
    @Test void adhkarPagesLayOutQuicklyWithoutClippingTheirCards() throws Exception {
        try(var store=new Store(temp.resolve("adhkar-layout.db"))) {
            var library=new DuaLibrary(store,new QuranText());
            fx(()->{
                var popup=new DuaPopup(){public void show(Content c){}public void hide(){}public void close(){}};
                var controller=new DuaController(library,AdhkarTest.at(store,"12:00"),popup,DuaController.timer(),()->new I18n("en"),()->false);
                var pane=new DuasPane(new I18n("en"),controller);
                try {
                    var root=new StackPane(pane);var scene=new Scene(root,1000,600);
                    scene.getStylesheets().add(getClass().getResource("/org/quranreader/app.css").toExternalForm());
                    settleResponsiveLayout(root);
                    for(var period:org.quranreader.data.Adhkar.Period.values())for(double width:new double[]{1000,500}) {
                        long start=System.nanoTime();pane.open(period);root.resize(width,600);settleResponsiveLayout(root);
                        assertTrue(System.nanoTime()-start<5_000_000_000L,"Nested cards must not be measured repeatedly");
                        assertEquals(controller.adhkar().entries(period).size(),pane.lookupAll(".adhkar-card").size());
                        for(var node:pane.lookupAll(".adhkar-card"))
                            for(var label:node.lookupAll(".quran-passage, .arabic-passage")) {
                                var text=(Label)label;
                                assertTrue(text.getHeight()>=text.prefHeight(text.getWidth())-1,"Adhkar text must not be cut off");
                            }
                    }
                } finally {pane.close();controller.close();}
            });
        }
    }
    @Test void personalDuaCanBeAddedThroughTheDialogAndSurvivesReopening() throws Exception {
        for(String language:new String[]{"ar","en"}) {
            Path file=temp.resolve("personal-"+language+".db");
            try(var store=new Store(file)) {
                var library=new DuaLibrary(store,new QuranText());
                fx(()->{
                    var popup=new DuaPopup(){public void show(Content c){}public void hide(){}public void close(){}};
                    var controller=new DuaController(library,AdhkarTest.at(store,"12:00"),popup,DuaController.timer(),()->new I18n(language),()->false);
                    var pane=new DuasPane(new I18n(language),controller);var stage=new javafx.stage.Stage();
                    stage.setScene(new Scene(pane,800,650));stage.show();pane.applyCss();pane.layout();
                    var failure=new AtomicReference<Throwable>();
                    try {
                        var add=(Button)pane.lookup("#dua-add");var list=(ListView<?>)pane.lookup("#dua-list");
                        assertTrue(add.localToScene(add.getBoundsInLocal()).getMaxY()<list.localToScene(list.getBoundsInLocal()).getMinY());
                        Platform.runLater(()->{
                            javafx.stage.Window dialog=null;
                            try {
                                dialog=javafx.stage.Window.getWindows().stream().filter(w->w!=stage&&w.getScene()!=null
                                        &&w.getScene().lookup("#dua-editor-text")!=null).findFirst().orElseThrow();
                                var scene=dialog.getScene();var save=(Button)scene.lookup("#dua-editor-save");
                                assertTrue(save.isDisabled());
                                ((TextArea)scene.lookup("#dua-editor-text")).setText("دعاء شخصي محفوظ");
                                ((TextField)scene.lookup("#dua-editor-reference")).setText("ملاحظتي");
                                assertFalse(save.isDisabled());save.fire();
                            } catch(Throwable e){failure.set(e);}
                            finally {
                                for(var window:java.util.List.copyOf(javafx.stage.Window.getWindows()))
                                    if(window instanceof javafx.stage.Stage owned&&owned.getOwner()==stage)owned.hide();
                            }
                        });
                        add.fire();
                        if(failure.get()!=null)throw new AssertionError("Personal dua dialog failed",failure.get());
                        assertEquals(78,library.state().entries().size());
                        assertEquals(library.state().entries().getLast(),list.getSelectionModel().getSelectedItem());
                    } finally {stage.close();pane.close();controller.close();}
                });
            }
            try(var reopened=new Store(file)) {
                var library=new DuaLibrary(reopened,new QuranText());var entry=library.state().entries().getLast();
                assertEquals("دعاء شخصي محفوظ",entry.text());assertEquals("ملاحظتي",entry.reference());assertFalse(library.isQuran(entry));
            }
        }
    }
    @Test void duaSettingsAndPersonalEditsSurvivePaneLanguageChanges() throws Exception {
        try(var store=new Store(temp.resolve("duas.db"))) {
            var library=new DuaLibrary(store,new QuranText());var shown=new AtomicReference<DuaPopup.Content>();
            fx(()->{
                var popup=new DuaPopup(){public void show(Content c){shown.set(c);}public void hide(){}public void close(){}};
                var controller=new DuaController(library,AdhkarTest.at(store,"12:00"),popup,DuaController.timer(),()->new I18n("ar"),()->false);
                var pane=new DuasPane(new I18n("en"),controller);var root=new StackPane(pane);new Scene(root,800,850);root.applyCss();root.layout();
                ((CheckBox)pane.lookup("#dua-enabled")).setSelected(true);
                ((Spinner<?>)pane.lookup("#dua-interval")).getEditor().setText("17");
                ((Spinner<?>)pane.lookup("#dua-duration")).getEditor().setText("23");
                ((Button)pane.lookup("#dua-save-settings")).fire();
                assertTrue(library.state().enabled());assertEquals(17,library.state().intervalMinutes());assertEquals(23,library.state().displaySeconds());
                var entry=library.state().entries().getFirst();library.edit(entry.id(),"دعاء شخصي محفوظ","ملاحظتي");
                pane.close();pane=new DuasPane(new I18n("ar"),controller);root.getChildren().setAll(pane);root.applyCss();root.layout();
                assertTrue(((CheckBox)pane.lookup("#dua-enabled")).isSelected());
                ((Button)pane.lookup("#dua-preview")).fire();assertEquals("دعاء شخصي محفوظ",shown.get().text());assertTrue(shown.get().source().contains("نص شخصي"));
                pane.close();controller.close();
            });
        }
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
    private static class NoActions implements ReaderPane.Actions {
        public void download(){} public void previous(){} public void next(){}
        public void reading(int s,int a){} public void bookmark(int s,int a){}
        public void markRead(int s){} public void setting(String k,String v){} public void tafsir(int s,int a){}
    }
    private static Download item(int surah,String status,long bytes) {
        return new Download("test/r1",surah,"original",status,bytes,100,"","","","");
    }
    @Test void mainButtonOffersDownloadUntilTheSurahIsStored() throws Exception {
        var quran=new QuranText();
        fx(()->{
            var player=new SurahPlayer();var requested=new AtomicInteger();var i18n=new I18n("en");
            var reader=new ReaderPane(i18n,player,new NoActions(){@Override public void download(){requested.incrementAndGet();}},32,true,1);
            new Scene(new StackPane(reader),1000,700);reader.show(quran.surah(1),"Test",1);
            var play=(Button)reader.lookup("#play");
            var root=(StackPane)reader.getScene().getRoot();
            reader.getScene().getStylesheets().add(getClass().getResource("/org/quranreader/app.css").toExternalForm());
            for(double width:new double[]{690,960,1015,1650}) {
                root.resize(width,700);settleResponsiveLayout(root);
                var next=reader.lookupAll(".button").stream().filter(n->i18n.text("next").equals(n.getAccessibleText())).findFirst().orElseThrow();
                double end=next.localToScene(next.getBoundsInLocal()).getMaxX();
                assertTrue(end<=width,"Next surah must fit at "+width);
                reader.lookupAll(".combo-box").stream().filter(n->n.getParent().getParent().isVisible())
                        .forEach(n->assertTrue(n.localToScene(n.getBoundsInLocal()).getMinX()>=end,"Playback options must not cover Next surah at "+width));
            }
            reader.download(false,null);assertTrue(play.isDisabled());
            reader.download(true,null);assertEquals(i18n.text("download"),play.getText());play.fire();assertEquals(1,requested.get());
            reader.download(true,item(1,"downloading",40));assertTrue(play.isDisabled());
            reader.download(true,item(1,"paused",40));assertEquals(i18n.text("resume"),play.getText());play.fire();assertEquals(2,requested.get());
            reader.download(true,item(1,"ready",100));assertEquals(i18n.text("play"),play.getText());
            assertTrue(play.isDisabled(),"Stored audio is still being verified");
            player.load(Path.of("unused.mp3"),org.quranreader.model.Timings.EMPTY,0);reader.refresh();
            assertFalse(play.isDisabled());assertEquals(i18n.text("play"),play.getText());player.close();
        });
    }
    @Test void ayahBookmarkIsShownAndUntimedAyahExplainsItself() throws Exception {
        var quran=new QuranText();
        fx(()->{
            var player=new SurahPlayer();var saved=new java.util.HashSet<Integer>();var notice=new AtomicReference<String>();
            var reader=new ReaderPane(new I18n("en"),player,new NoActions(){
                @Override public void bookmark(int s,int a){if(!saved.remove(a))saved.add(a);}
                @Override public java.util.Set<Integer> bookmarks(int s){return java.util.Set.copyOf(saved);}
                @Override public void notice(String key){notice.set(key);}
            },32,true,1);
            var root=new StackPane(reader);var scene=new Scene(root,1000,700);
            scene.getStylesheets().add(getClass().getResource("/org/quranreader/app.css").toExternalForm());
            reader.show(quran.surah(112),"Test",1);settleResponsiveLayout(root);
            var cell=reader.lookupAll(".list-cell").stream().filter(n->n instanceof ListCell<?> c&&c.getItem() instanceof QuranText.Verse v&&v.ayah()==2)
                    .findFirst().orElseThrow();
            var actions=cell.lookupAll(".ayah-action").stream().map(n->(Button)n).toList();assertEquals(3,actions.size());
            actions.get(2).fire();assertEquals(java.util.Set.of(2),saved);assertEquals(2,reader.selectedAyah());
            assertEquals(1,reader.lookupAll(".marked").size());
            actions.get(2).fire();assertTrue(saved.isEmpty());assertEquals(0,reader.lookupAll(".marked").size());
            actions.get(0).fire();assertEquals("downloadToPlay",notice.get());player.close();
        });
    }
    @Test void downloadProgressKeepsTheButtonBeingClicked() throws Exception {
        var quran=new QuranText();
        fx(()->{
            var downloads=new java.util.HashMap<String,Download>();var paused=new AtomicInteger();
            var pane=new DownloadsPane(new I18n("en"),quran,downloads,new DownloadsPane.Actions(){
                public void download(int s){} public void pause(int s){paused.set(s);} public void remove(int s){} public void all(){} public void pauseAll(){}
            });
            var root=new StackPane(pane);new Scene(root,1000,700);
            pane.recitation(new Recitation("test/r1","قارئ","Reader","murattal",java.util.List.of(1,2,3),false));
            settleResponsiveLayout(root);
            var list=(ListView<?>)pane.lookup("#downloads-list");
            java.util.function.Supplier<Button> button=()->list.lookupAll(".list-cell").stream()
                    .filter(n->n instanceof ListCell<?> c&&c.getItem() instanceof QuranText.Surah s&&s.number()==2)
                    .findFirst().orElseThrow().lookupAll(".button").stream().map(n->(Button)n).findFirst().orElseThrow();
            var before=button.get();
            for(int bytes=10;bytes<60;bytes+=10){var d=item(2,"downloading",bytes);downloads.put(d.key(),d);pane.progress(d);root.layout();}
            assertSame(before,button.get());before.fire();assertEquals(2,paused.get());
            var done=item(2,"ready",100);downloads.put(done.key(),done);pane.refresh();
            ((CheckBox)pane.lookup("#downloads-only")).fire();assertEquals(1,list.getItems().size());
        });
    }
    @Test void savedAyahIsVisibleAfterOpeningALongSurah() throws Exception {
        var quran=new QuranText();var stage=new AtomicReference<javafx.stage.Stage>();var reader=new AtomicReference<ReaderPane>();
        var player=new SurahPlayer();
        try {
            fx(()->{
                reader.set(new ReaderPane(new I18n("ar"),player,new NoActions(),32,true,1));
                // As at startup: the text is chosen before the window has any size, then loaded again.
                reader.get().show(quran.surah(2),"Test",255);
                stage.set(new javafx.stage.Stage());stage.get().setScene(new Scene(new StackPane(reader.get()),900,600));stage.get().show();
                reader.get().show(quran.surah(2),"Test",255);
            });
            Thread.sleep(1200);
            fx(()->{
                var list=reader.get().lookup("#verse-list");assertEquals(1,list.getOpacity(),"The text must be revealed");var view=list.localToScene(list.getBoundsInLocal());
                assertTrue(list.lookupAll(".list-cell").stream().anyMatch(n->n.isVisible()&&n instanceof ListCell<?> c
                        &&c.getItem() instanceof QuranText.Verse v&&v.ayah()==255&&n.localToScene(n.getBoundsInLocal()).intersects(view)));
            });
        } finally {fx(()->{if(stage.get()!=null)stage.get().close();player.close();});}
    }
    @Test void reciterListSearchesAndFiltersDownloads() throws Exception {
        fx(()->{
            var first=new Recitation("a/r1","أحمد","Ahmad","murattal",java.util.List.of(1),false);
            var second=new Recitation("test/r1","محمود","Mahmoud","mujawwad",java.util.List.of(2),false);
            var chosen=new AtomicReference<String>();
            var picker=new ReciterPicker(new I18n("en"),Recitation::nameEn,(r,local)->chosen.set(r.code()+local),()->{});
            new Scene(new StackPane(picker),500,500);
            picker.update(java.util.List.of(first,second),java.util.List.of(item(2,"ready",100)),first);
            var list=(ListView<?>)picker.lookup("#reciter-list");var search=(TextField)picker.lookup("#reciter-search");
            search.setText("احمد");assertEquals(java.util.List.of(first),java.util.List.copyOf(list.getItems()));
            search.setText("");((CheckBox)picker.lookup("#reciter-downloaded")).fire();
            assertEquals(java.util.List.of(second),java.util.List.copyOf(list.getItems()));
            search.fireEvent(new javafx.event.ActionEvent());assertEquals("test/r1true",chosen.get());
        });
    }
}
