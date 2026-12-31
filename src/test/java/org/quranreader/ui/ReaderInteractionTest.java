package org.quranreader.ui;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.*;
import org.quranreader.SurahPlayer;
import org.quranreader.data.QuranText;
import org.quranreader.model.*;

@EnabledOnOs(OS.WINDOWS)
class ReaderInteractionTest {
    private static QuranText quran;
    @BeforeAll static void start() throws Exception {
        quran=new QuranText();var ready=new CountDownLatch(1);
        try {Platform.startup(ready::countDown);}catch(IllegalStateException running){Platform.runLater(ready::countDown);}
        assertTrue(ready.await(15,TimeUnit.SECONDS));Platform.setImplicitExit(false);
    }
    private static void fx(Runnable work) throws Exception {
        var task=new FutureTask<Void>(work,null);Platform.runLater(task);task.get(20,TimeUnit.SECONDS);
    }
    private static MushafReader reader(SurahPlayer player,boolean follow) {
        return new MushafReader(new I18n("en"),player,new ReaderPane.Actions(){
            public void download(){} public void previous(){} public void next(){} public void reading(int s,int a){}
            public void bookmark(int s,int a){} public void markRead(int s){} public void setting(String k,String v){} public void tafsir(int s,int a){}
        },null,url->{},new Button("reciter"),32,follow,1);
    }
    @Test void rebuildingFollowsAudioOnlyWhenEnabled() throws Exception {
        fx(()->{
            try(var player=new SurahPlayer()) {
                player.load(Path.of("unused.mp3"),new Timings(List.of(new Timing(2,1000,5000)),true),0,10);
                player.seek(2);
                var following=reader(player,true);following.show(quran.surah(1),"reciter",5);
                assertEquals(2,following.selectedAyah());
                var independent=reader(player,false);independent.show(quran.surah(1),"reciter",5);
                assertEquals(5,independent.selectedAyah());
            }
        });
    }
    @Test void untimedKeyboardSeekingMovesSecondsAndClampsAtEnds() throws Exception {
        fx(()->{
            try(var player=new SurahPlayer()) {
                player.load(Path.of("unused.mp3"),Timings.EMPTY,40,100);
                var reader=reader(player,false);reader.show(quran.surah(1),"reciter",3);
                var track=reader.bar().lookup("#ayah-track");
                track.fireEvent(key(KeyCode.RIGHT));assertEquals(45,player.positionProperty().get());
                track.fireEvent(key(KeyCode.LEFT));assertEquals(40,player.positionProperty().get());
                player.seek(99);track.fireEvent(key(KeyCode.RIGHT));assertEquals(100,player.positionProperty().get());
                player.seek(1);track.fireEvent(key(KeyCode.LEFT));assertEquals(0,player.positionProperty().get());
                assertEquals(3,reader.selectedAyah(),"Time seeking must not change the reading selection without timing data");
            }
        });
    }
    @Test void scrollbarReleaseSavesPositionButAutomaticRevealDoesNot() throws Exception {
        var stage=new AtomicReference<Stage>();var page=new AtomicReference<MushafPage>();var reached=new AtomicInteger();
        try {
            fx(()->{
                var text=new MushafPage(new I18n("en"),30,new MushafPage.Actions(){
                    public void select(int a){} public void play(int a){} public void reached(int a){reached.set(a);} public void zoom(int d){}
                });page.set(text);
                var window=new Stage();stage.set(window);window.setScene(new Scene(new StackPane(text),560,520));window.show();
                text.show(quran.surah(2),1,Set.of());
            });
            Thread.sleep(1000);assertEquals(0,reached.get());
            fx(()->{
                var bar=page.get().lookupAll(".scroll-bar").stream().map(ScrollBar.class::cast)
                        .filter(b->b.getOrientation()==javafx.geometry.Orientation.VERTICAL).findFirst().orElseThrow();
                bar.fireEvent(mouse(MouseEvent.MOUSE_PRESSED));bar.setValue(bar.getMax());
                bar.fireEvent(mouse(MouseEvent.MOUSE_RELEASED));
            });
            Thread.sleep(1200);assertTrue(reached.get()>1,"Dragging down must save a later ayah");
            reached.set(0);fx(()->page.get().select(20));Thread.sleep(1000);
            assertEquals(0,reached.get(),"Playback/bookmark reveals must not be recorded as user scrolling");
        } finally {fx(()->{if(stage.get()!=null)stage.get().close();});}
    }
    private static KeyEvent key(KeyCode code){return new KeyEvent(KeyEvent.KEY_PRESSED,"","",code,false,false,false,false);}
    private static MouseEvent mouse(javafx.event.EventType<MouseEvent> type) {
        return new MouseEvent(type,1,1,1,1,MouseButton.PRIMARY,1,false,false,false,false,true,false,false,false,false,true,null);
    }
}
