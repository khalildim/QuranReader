package org.quranreader.ui;

import java.util.function.*;
import javafx.animation.PauseTransition;
import javafx.beans.property.*;
import javafx.util.Duration;
import org.quranreader.data.*;

/**
 * Morning adhkar in the morning, evening adhkar in the evening, and daily dhikr in turn with the personal list otherwise.
 * One application-scoped schedule; tab/language changes cannot create extra timers.
 */
public final class DuaController implements AutoCloseable {
    public interface Scheduler {void schedule(Duration delay,Runnable action);void cancel();}
    public static Scheduler timer() {
        return new Scheduler() {
            final PauseTransition timer=new PauseTransition();
            public void schedule(Duration delay,Runnable action){timer.stop();timer.setDuration(delay);timer.setOnFinished(e->action.run());timer.playFromStart();}
            public void cancel(){timer.stop();}
        };
    }
    private final DuaLibrary library;
    private final Adhkar adhkar;
    private final DuaPopup popup;
    private final Scheduler timer;
    private final Supplier<I18n> language;
    private final BooleanSupplier dark,mushaf;
    private final StringProperty status=new SimpleStringProperty("");
    private final IntegerProperty counted=new SimpleIntegerProperty();
    private Object sessions;
    private boolean closed,started,paused,duaNext;
    public DuaController(DuaLibrary library,Adhkar adhkar,DuaPopup popup,Scheduler timer,Supplier<I18n> language,BooleanSupplier dark) {
        this(library,adhkar,popup,timer,language,dark,()->false);
    }
    public DuaController(DuaLibrary library,Adhkar adhkar,DuaPopup popup,Scheduler timer,Supplier<I18n> language,BooleanSupplier dark,BooleanSupplier mushaf) {
        this.library=library;this.adhkar=adhkar;this.popup=popup;this.timer=timer;this.language=language;this.dark=dark;this.mushaf=mushaf;
        sessions=adhkar.sessions();
    }
    public DuaLibrary library(){return library;}
    public Adhkar adhkar(){return adhkar;}
    public ReadOnlyStringProperty statusProperty(){return status;}
    /** Changes whenever counts change away from the page that shows them: on a reminder, or when a new day begins. */
    public ReadOnlyIntegerProperty countedProperty(){return counted;}
    /** Called regularly, so that an open page starts afresh with the day. */
    public void checkDay() {
        var now=adhkar.sessions();if(closed||now.equals(sessions))return;
        sessions=now;counted.set(counted.get()+1);
    }
    /** A reminder on which the reader stopped, or which they clicked, counts as one recitation. */
    private void read(Adhkar.Dhikr dhikr) {
        if(closed||adhkar.isRead(dhikr))return;
        try {adhkar.recite(dhikr);} catch(RuntimeException e){saveFailed();return;}
        counted.set(counted.get()+1);if(adhkar.isRead(dhikr))progressed();
    }
    public void start(){if(!started&&!closed){started=true;reschedule();}}
    public void changed(){if(closed)return;paused=false;status.set("");popup.hide();reschedule();}
    private void reschedule() {
        timer.cancel();
        if(!started||closed||paused||!library.state().enabled())return;
        long interval=library.state().intervalMinutes()*60L;
        var due=adhkar.delay(interval);
        if(due.isEmpty()) {
            var period=adhkar.untilNextPeriod();boolean none=library.state().entries().isEmpty();
            if(none&&period.isEmpty()&&!adhkar.daily())return;
            // Start each period on time; with nothing to show, look at the clock again regularly.
            due=java.util.OptionalLong.of(Math.min(none?Math.min(1800,interval):interval,period.orElse(Long.MAX_VALUE)));
        }
        timer.schedule(Duration.seconds(due.getAsLong()),this::tick);
    }
    private void tick() {
        if(closed||paused||!library.state().enabled())return;
        try {
            // Let the entire remaining display time finish, including after the pointer leaves.
            // Queued desktop displays count too; no entry is consumed while waiting.
            if(popup.isShowing()){timer.schedule(Duration.seconds(1),this::tick);return;}
            showDue();reschedule();
        }
        catch(RuntimeException e){failed();}
    }
    /** Turns reminders on or off, or changes how often they appear, keeping every other setting. */
    public void remind(boolean enabled,int minutes) {
        library.settings(enabled,minutes,library.state().displaySeconds());changed();
    }
    /** Shows the next dua now, as if its time had come. */
    public void showNext() {
        if(closed)return;
        try {showDue();reschedule();} catch(RuntimeException e){failed();}
    }
    private void showDue() {
        var dhikr=adhkar.next();
        if(dhikr.isEmpty()) {
            boolean dua=duaNext&&!library.state().entries().isEmpty();
            if(!dua)dhikr=adhkar.nextDaily();
            duaNext=!dua;
        }
        if(dhikr.isPresent())show(dhikr.get());else library.next().ifPresent(this::show);
    }
    /** Adhkar were read or restarted on their page, which changes what is still due. */
    public void progressed(){if(!closed&&!paused)reschedule();}
    public void preview(DuaLibrary.Entry entry){if(!closed)show(entry);}
    public void preview(Adhkar.Dhikr dhikr){if(!closed)show(dhikr);}
    private void show(DuaLibrary.Entry entry) {
        var i18n=language.get();
        popup.show(content(i18n,i18n.text("duaReminder"),entry.text(),source(entry,i18n),library.state().displaySeconds()));
    }
    private DuaPopup.Content content(I18n i18n,String title,String text,String source,int seconds) {
        return new DuaPopup.Content(title,text,source,i18n.text("duaDismiss"),dark.getAsBoolean(),i18n.arabic(),seconds,
                mushaf.getAsBoolean()?new DuaPopup.Hints(i18n.text("popupHeld"),i18n.text("popupCounting"),""):null);
    }
    private void show(Adhkar.Dhikr dhikr) {
        var i18n=language.get();boolean arabic=i18n.arabic();
        String title=i18n.text(AdhkarView.title(dhikr.period()))
                +(dhikr.count()>1?" · "+i18n.text("adhkarRepeat",dhikr.count()):"");
        // Long adhkar stay long enough to be read, about two words a second.
        int seconds=Math.max(library.state().displaySeconds(),Math.min(120,dhikr.text().split("\\s+").length/2+5));
        var content=content(i18n,title,dhikr.text(),dhikr.grade(arabic)+" · "+dhikr.reference(arabic),seconds);
        if(content.hints()!=null&&!adhkar.isRead(dhikr))content=content.counted(i18n.text("popupRead",Math.min(dhikr.count(),adhkar.count(dhikr)+1),dhikr.count()));
        popup.show(content,()->read(dhikr));
    }
    public String source(DuaLibrary.Entry entry,I18n i18n) {
        var hadith=library.sunnah().source(entry);
        if(hadith.isPresent()) {
            var source=hadith.get();
            String occasion=source.occasion(i18n.arabic());
            return source.grade(i18n.arabic())+" · "+source.reference(i18n.arabic())+(occasion.isEmpty()?"":" · "+occasion);
        }
        int last=library.lastAyah(entry);
        return last>0?i18n.text("duaQuran",entry.surah(),last==entry.ayah()?last:entry.ayah()+"–"+last):
                i18n.text("duaPersonal")+(entry.reference().isBlank()?"":" · "+entry.reference());
    }
    public void failed(){if(closed)return;paused=true;timer.cancel();popup.hide();status.set("duaError");}
    public void saveFailed(){if(closed)return;paused=true;timer.cancel();popup.hide();status.set("duaSaveError");}
    @Override public void close(){closed=true;timer.cancel();popup.close();}
}
