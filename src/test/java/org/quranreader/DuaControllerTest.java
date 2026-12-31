package org.quranreader;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.util.*;
import javafx.util.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.quranreader.data.*;
import org.quranreader.ui.*;

class DuaControllerTest {
    @TempDir Path temp;
    private static final class Timer implements DuaController.Scheduler {
        Runnable task;Duration delay;int scheduled;
        public void schedule(Duration delay,Runnable action){this.delay=delay;task=action;scheduled++;}
        public void cancel(){task=null;}
        void fire(){var action=task;task=null;if(action!=null)action.run();}
    }
    private static final class Popup implements DuaPopup {
        List<Content> shown=new ArrayList<>();boolean closed,hovered,showing;int hidden;
        Runnable read;
        public void show(Content content){shown.add(content);read=null;}
        public void show(Content content,Runnable read){show(content);this.read=read;}
        public void hide(){hidden++;}
        public void close(){closed=true;}
        public boolean isHovered(){return hovered;}
        public boolean isShowing(){return showing||hovered;}
    }
    @Test void disputedSourceAppearsInBothLanguagesAndEditsBecomePersonal() throws Exception {
        try(var store=new Store(temp.resolve("sources.db"))) {
            var library=new DuaLibrary(store,new QuranText());var entry=library.sunnah().sources().get(48).entry();
            var popup=new Popup();var controller=new DuaController(library,AdhkarTest.at(store,"12:00"),popup,new Timer(),()->new I18n("en"),()->false);
            assertTrue(controller.source(entry,new I18n("ar")).startsWith("مختلف في صحته"));
            controller.preview(entry);assertTrue(popup.shown.getFirst().source().startsWith("Disputed authenticity"));
            assertTrue(controller.source(library.sunnah().sources().get(2).entry(),new I18n("en")).endsWith("In bowing and prostration"));
            assertTrue(controller.source(library.state().entries().get(12),new I18n("en")).contains("20:25–26"));
            var edited=library.edit(entry.id(),"My edited dua","");
            assertEquals("Personal entry",controller.source(edited,new I18n("en")));controller.close();
        }
    }
    @Test void oneScheduleRotatesWithoutBurstsAndRespectsChangesAndShutdown() throws Exception {
        try(var store=new Store(temp.resolve("library.db"))) {
            var library=new DuaLibrary(store,new QuranText());library.settings(true,5,12);
            var timer=new Timer();var popup=new Popup();
            var controller=new DuaController(library,AdhkarTest.at(store,"12:00"),popup,timer,()->new I18n("en"),()->true);
            controller.start();controller.start();assertEquals(1,timer.scheduled);assertEquals(Duration.minutes(5),timer.delay);assertTrue(popup.shown.isEmpty());
            timer.fire();assertEquals(1,popup.shown.size());assertEquals(library.state().entries().getFirst().text(),popup.shown.getFirst().text());
            timer.fire();assertEquals(library.state().entries().get(1).text(),popup.shown.getLast().text());
            assertEquals(12,popup.shown.getLast().seconds());assertTrue(popup.shown.getLast().dark());
            library.settings(true,9,20);controller.changed();assertEquals(Duration.minutes(9),timer.delay);assertTrue(popup.hidden>0);
            Runnable stale=timer.task;controller.close();stale.run();assertNull(timer.task);assertTrue(popup.closed);assertEquals(2,popup.shown.size());
        }
    }
    @Test void disabledAndEmptyListsDoNotScheduleAndPreviewDoesNotAdvanceTheSequence() throws Exception {
        try(var store=new Store(temp.resolve("library.db"))) {
            var library=new DuaLibrary(store,new QuranText());var timer=new Timer();var popup=new Popup();
            var controller=new DuaController(library,AdhkarTest.at(store,"12:00"),popup,timer,()->new I18n("ar"),()->false);
            controller.start();assertNull(timer.task);
            controller.preview(library.state().entries().getFirst());assertEquals("",library.state().lastId());assertEquals(1,popup.shown.size());
            assertTrue(popup.shown.getFirst().arabic());
            library.settings(true,1,3);controller.changed();assertNotNull(timer.task);
            for(var entry:List.copyOf(library.state().entries()))library.remove(entry.id());controller.changed();
            assertNotNull(timer.task,"Timed adhkar do not need personal duas");
            controller.adhkar().daily(true);controller.adhkar().settings(new Adhkar.Settings(false,300,660,930,1260));controller.changed();
            assertNotNull(timer.task,"Daily dhikr do not need personal duas");controller.adhkar().daily(false);
            controller.adhkar().settings(new Adhkar.Settings(false,300,660,930,1260));controller.changed();assertNull(timer.task);
            controller.close();
        }
    }
    @Test void displayFailurePausesUntilExplicitSettingsRetry() throws Exception {
        try(var store=new Store(temp.resolve("library.db"))) {
            var library=new DuaLibrary(store,new QuranText());library.settings(true,1,3);
            var timer=new Timer();var popup=new Popup();
            var controller=new DuaController(library,AdhkarTest.at(store,"12:00"),popup,timer,()->new I18n("en"),()->false);
            controller.start();var pending=timer.task;controller.failed();assertNull(timer.task);pending.run();assertTrue(popup.shown.isEmpty());
            assertEquals("duaError",controller.statusProperty().get());assertTrue(library.state().enabled());
            controller.changed();assertNotNull(timer.task);controller.close();
        }
    }
    @Test void hoveringDelaysNextReminderWithoutSkippingDuas() throws Exception {
        try(var store=new Store(temp.resolve("library.db"))) {
            var library=new DuaLibrary(store,new QuranText());library.settings(true,1,3);
            var timer=new Timer();var popup=new Popup();
            var controller=new DuaController(library,AdhkarTest.at(store,"12:00"),popup,timer,()->new I18n("en"),()->false);
            controller.start();timer.fire();String previous=library.state().lastId();popup.hovered=true;
            timer.fire();timer.fire();assertEquals(1,popup.shown.size());assertEquals(previous,library.state().lastId());assertEquals(Duration.seconds(1),timer.delay);
            popup.hovered=false;timer.fire();assertEquals(2,popup.shown.size());
            assertEquals(library.state().entries().get(1).text(),popup.shown.getLast().text());assertEquals(Duration.minutes(1),timer.delay);
            controller.close();
        }
    }
    @Test void leavingDoesNotAllowAnotherReminderToReplaceTheRemainingCountdown() throws Exception {
        try(var store=new Store(temp.resolve("remaining.db"))) {
            var library=new DuaLibrary(store,new QuranText());library.settings(true,1,20);
            var timer=new Timer();var popup=new Popup();
            var controller=new DuaController(library,AdhkarTest.at(store,"12:00"),popup,timer,()->new I18n("en"),()->false);
            controller.start();timer.fire();String first=library.state().lastId();
            popup.showing=true;popup.hovered=true;timer.fire();
            popup.hovered=false;timer.fire();timer.fire();
            assertEquals(1,popup.shown.size());assertEquals(first,library.state().lastId());
            popup.hovered=true;timer.fire();assertEquals(1,popup.shown.size());
            popup.hovered=false;popup.showing=false;timer.fire();
            assertEquals(2,popup.shown.size());assertEquals(library.state().entries().get(1).text(),popup.shown.getLast().text());
            controller.close();
        }
    }
    @Test void readingAReminderCountsAndSurvivesReopening() throws Exception {
        var file=temp.resolve("read.db");
        try(var store=new Store(file)) {
            var adhkar=AdhkarTest.at(store,"08:00");var popup=new Popup();
            var controller=new DuaController(new DuaLibrary(store,new QuranText()),adhkar,popup,new Timer(),()->new I18n("en"),()->false,()->true);
            var entries=adhkar.entries(Adhkar.Period.MORNING);var once=entries.stream().filter(d->d.count()==1).findFirst().orElseThrow();
            var thrice=entries.stream().filter(d->d.count()==3).findFirst().orElseThrow();
            controller.preview(once);assertEquals("Counted: 1 of 1. Click to close.",popup.shown.getLast().hints().read());
            assertFalse(adhkar.isRead(once));popup.read.run();assertTrue(adhkar.isRead(once));assertEquals(1,controller.countedProperty().get());
            controller.preview(thrice);popup.read.run();assertEquals(1,adhkar.count(thrice));assertFalse(adhkar.isRead(thrice));
            controller.preview(once);popup.read.run();assertEquals(2,controller.countedProperty().get(),"Already complete");
            controller.close();
        }
        try(var store=new Store(file)) {
            var adhkar=AdhkarTest.at(store,"20:00");var entries=adhkar.entries(Adhkar.Period.MORNING);
            assertEquals(1,adhkar.readCount(Adhkar.Period.MORNING));
            assertEquals(1,adhkar.count(entries.stream().filter(d->d.count()==3).findFirst().orElseThrow()));
        }
    }
}
