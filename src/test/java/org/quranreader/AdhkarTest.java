package org.quranreader;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.quranreader.data.*;
import org.quranreader.data.Adhkar.Period;
import org.quranreader.ui.*;

class AdhkarTest {
    @TempDir Path temp;
    @Test void partialCountsSurviveReopeningAndResetWithTheirSession() throws Exception {
        Path file=temp.resolve("partial.db");var time=new Time("2026-12-30T12:00");var quran=new QuranText();
        try(var store=new Store(file)) {
            var adhkar=new Adhkar(store,quran,time);var dhikr=adhkar.entries(Period.DAY).getFirst();
            for(int i=0;i<60;i++)adhkar.recite(dhikr);
            assertEquals(60,adhkar.count(dhikr));assertFalse(adhkar.isRead(dhikr));
        }
        try(var store=new Store(file)) {
            var adhkar=new Adhkar(store,quran,time);var dhikr=adhkar.entries(Period.DAY).getFirst();
            assertEquals(60,adhkar.count(dhikr));adhkar.recite(dhikr);
            assertEquals(61,new Adhkar(store,quran,time).count(dhikr));
            adhkar.restart(Period.DAY);assertEquals(0,new Adhkar(store,quran,time).count(dhikr));
            adhkar.recite(dhikr);time.set("2026-12-31T04:59");
            assertEquals(1,new Adhkar(store,quran,time).count(dhikr));
            time.set("2026-12-31T05:00");assertEquals(0,new Adhkar(store,quran,time).count(dhikr));
        }
    }
    /** A clock that the test moves. */
    private static final class Time extends Clock {
        LocalDateTime now;
        Time(String value){set(value);}
        void set(String value){now=LocalDateTime.parse(value);}
        public ZoneId getZone(){return ZoneOffset.UTC;}
        public Clock withZone(ZoneId zone){return this;}
        public Instant instant(){return now.toInstant(ZoneOffset.UTC);}
    }
    /** Without daily dhikr, so that tests of the personal list see only that list. */
    static Adhkar at(Store store,String time) {
        try {var adhkar=new Adhkar(store,new QuranText(),new Time("2026-12-30T"+time));adhkar.daily(false);return adhkar;} catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}
    }

    @Test void textsAreSourcedAndQuranPassagesAreUnchanged() throws Exception {
        try(var store=new Store(temp.resolve("a.db"))) {
            var quran=new QuranText();var adhkar=at(store,"12:00");var ids=new HashSet<String>();
            for(var period:List.of(Period.MORNING,Period.EVENING)) {
                assertEquals(15,adhkar.entries(period).size());
                for(var d:adhkar.entries(period)) {
                    assertTrue(ids.add(d.id()));assertTrue(d.text().length()<=DuaLibrary.MAX_TEXT);assertFalse(d.reference(true).isBlank());
                }
                assertEquals(quran.surah(2).verses().get(254).text(),adhkar.entries(period).getFirst().text());
                assertEquals(3,adhkar.entries(period).get(1).count());
            }
            assertTrue(adhkar.entries(Period.MORNING).get(4).text().startsWith("أَصْبَحْنَا وَأَصْبَحَ"));
            assertTrue(adhkar.entries(Period.EVENING).get(4).text().startsWith("أَمْسَيْنَا وَأَمْسَى"));
            assertTrue(adhkar.entries(Period.MORNING).stream().noneMatch(d->d.text().contains("اللَّيْلَةِ")));
        }
    }
    @Test void periodsFollowTheClockIncludingPastMidnight() throws Exception {
        try(var store=new Store(temp.resolve("b.db"))) {
            var time=new Time("2026-12-30T04:59");var adhkar=new Adhkar(store,new QuranText(),time);
            assertEquals(Optional.empty(),adhkar.current());assertEquals(61,adhkar.untilNextPeriod().orElseThrow());
            time.set("2026-12-30T05:00");assertEquals(Optional.of(Period.MORNING),adhkar.current());
            time.set("2026-12-30T11:00");assertEquals(Optional.empty(),adhkar.current());
            time.set("2026-12-30T15:30");assertEquals(Optional.of(Period.EVENING),adhkar.current());
            adhkar.settings(new Adhkar.Settings(true,300,660,930,60));
            time.set("2026-12-30T23:50");var first=adhkar.next().orElseThrow();adhkar.recite(first);
            time.set("2026-12-31T00:30");assertEquals(Optional.of(Period.EVENING),adhkar.current());
            assertTrue(adhkar.isRead(first),"After midnight it is still the same evening");
            time.set("2026-12-31T01:00");assertEquals(Optional.empty(),adhkar.current());
            time.set("2026-12-31T16:00");assertFalse(adhkar.isRead(first));assertEquals(first,adhkar.next().orElseThrow());
        }
    }
    @Test void overlappingEmptyOrOutOfRangeTimesAreRejected() throws Exception {
        try(var store=new Store(temp.resolve("c.db"))) {
            var adhkar=at(store,"12:00");
            for(var bad:List.of(new Adhkar.Settings(true,300,300,930,1260),new Adhkar.Settings(true,300,960,930,1260),
                    new Adhkar.Settings(true,300,660,930,330),new Adhkar.Settings(true,300,660,930,1440)))
                assertThrows(IllegalArgumentException.class,()->adhkar.settings(bad));
            assertEquals(Adhkar.DEFAULTS,adhkar.settings());
            var late=new Adhkar.Settings(false,360,600,900,1200);adhkar.settings(late);assertEquals(late,at(store,"12:00").settings());
            store.setPreference(Adhkar.KEY,"not json");assertEquals(Adhkar.DEFAULTS,at(store,"12:00").settings());
        }
    }
    @Test void countingMarksAsReadAndSurvivesRestartUntilTheNextDay() throws Exception {
        try(var store=new Store(temp.resolve("d.db"))) {
            var adhkar=at(store,"07:00");var three=adhkar.entries(Period.MORNING).get(1);
            adhkar.recite(three);adhkar.recite(three);assertFalse(adhkar.isRead(three));assertEquals(2,adhkar.count(three));
            adhkar.recite(three);assertTrue(adhkar.isRead(three));
            var reopened=at(store,"08:00");assertTrue(reopened.isRead(three));assertEquals(1,reopened.readCount(Period.MORNING));
            reopened.next();assertEquals(reopened.entries(Period.MORNING).get(2),reopened.next().orElseThrow(),"Reminders skip what was read");
            reopened.restart(Period.MORNING);assertEquals(0,reopened.readCount(Period.MORNING));
            assertEquals(reopened.entries(Period.MORNING).getFirst(),reopened.next().orElseThrow());
        }
    }
    @Test void dailyDhikrAreSourcedSkippedWhenReadAndRenewedEachMorning() throws Exception {
        try(var store=new Store(temp.resolve("f.db"))) {
            var time=new Time("2026-12-30T12:00");var adhkar=new Adhkar(store,new QuranText(),time);var day=adhkar.entries(Period.DAY);
            assertEquals(List.of(100,100,100,1,1,1),day.stream().map(Adhkar.Dhikr::count).toList());assertTrue(adhkar.daily());
            adhkar.recite(day.get(3));assertTrue(adhkar.isRead(day.get(3)));
            for(int i:new int[]{0,1,2,4,5})assertEquals(day.get(i),adhkar.nextDaily().orElseThrow());
            assertTrue(adhkar.nextDaily().isEmpty());
            time.set("2026-12-31T04:00");assertTrue(adhkar.nextDaily().isEmpty());
            time.set("2026-12-31T05:00");assertEquals(day.getFirst(),adhkar.nextDaily().orElseThrow());
            adhkar.daily(false);assertTrue(adhkar.nextDaily().isEmpty());assertFalse(new Adhkar(store,new QuranText(),time).daily());
        }
    }
    @Test void aWholeDayShowsMorningThenPersonalThenEveningThenPersonal() throws Exception {
        try(var store=new Store(temp.resolve("e.db"))) {
            var time=new Time("2026-12-30T04:00");var library=new DuaLibrary(store,new QuranText());library.settings(true,45,10);
            var adhkar=new Adhkar(store,new QuranText(),time);
            var task=new Runnable[1];var delay=new javafx.util.Duration[1];
            var timer=new DuaController.Scheduler(){public void schedule(javafx.util.Duration d,Runnable r){delay[0]=d;task[0]=r;}public void cancel(){task[0]=null;}};
            var shown=new ArrayList<String>();
            var popup=new DuaPopup(){public void show(Content c){
                shown.add((c.title().startsWith("Morning")?"M":c.title().startsWith("Evening")?"E":c.title().startsWith("Daily dhikr")?"r":"d")+time.now.getHour());}public void hide(){}public void close(){}};
            var controller=new DuaController(library,adhkar,popup,timer,()->new I18n("en"),()->false);controller.start();
            while(true) {
                time.now=time.now.plusSeconds((long)delay[0].toSeconds());
                if(!time.now.isBefore(LocalDateTime.parse("2026-12-31T04:00")))break;
                task[0].run();
            }
            String order=String.join("",shown.stream().map(s->s.substring(0,1)).toList());
            assertTrue(order.matches("[dr]+M{15}[dr]+E{15}[dr]+"),order);
            // One before 05:00 still belongs to the previous day; then each of the six appears once.
            assertEquals(7,order.chars().filter(c->c=='r').count(),order);assertFalse(order.contains("rr"),order);
            assertEquals("M5",shown.stream().filter(s->s.startsWith("M")).findFirst().orElseThrow(),"The morning starts on time");
            assertTrue(shown.stream().filter(s->s.startsWith("M")).allMatch(s->Integer.parseInt(s.substring(1))<11));
            assertTrue(shown.stream().filter(s->s.startsWith("E")).allMatch(s->Integer.parseInt(s.substring(1))<21));
            controller.close();
        }
    }
    @Test void startingLaterThanNowKeepsWhatWasCountedToday() throws Exception {
        try(var store=new Store(temp.resolve("later.db"))) {
            var adhkar=at(store,"08:00");var first=adhkar.entries(Adhkar.Period.MORNING).stream().filter(d->d.count()==3).findFirst().orElseThrow();
            adhkar.recite(first);var before=adhkar.sessions();
            adhkar.settings(new Adhkar.Settings(true,9*60,11*60,930,1260));
            assertNotEquals(before,adhkar.sessions());assertEquals(1,adhkar.count(first));
            assertEquals(1,at(store,"09:30").count(first),"The new start time is still the same day");
        }
    }
}
