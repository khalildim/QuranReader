package org.quranreader.ui;

import java.util.function.*;
import javafx.animation.PauseTransition;
import javafx.beans.property.*;
import javafx.util.Duration;
import org.quranreader.data.DuaLibrary;

/** One application-scoped schedule; tab/language changes cannot create extra timers. */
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
    private final DuaPopup popup;
    private final Scheduler timer;
    private final Supplier<I18n> language;
    private final BooleanSupplier dark;
    private final StringProperty status=new SimpleStringProperty("");
    private boolean closed,started,paused;
    public DuaController(DuaLibrary library,DuaPopup popup,Scheduler timer,Supplier<I18n> language,BooleanSupplier dark) {
        this.library=library;this.popup=popup;this.timer=timer;this.language=language;this.dark=dark;
    }
    public DuaLibrary library(){return library;}
    public ReadOnlyStringProperty statusProperty(){return status;}
    public void start(){if(!started&&!closed){started=true;reschedule();}}
    public void changed(){if(closed)return;paused=false;status.set("");popup.hide();reschedule();}
    private void reschedule() {
        timer.cancel();
        if(started&&!closed&&!paused&&library.state().enabled()&&!library.state().entries().isEmpty())
            timer.schedule(Duration.minutes(library.state().intervalMinutes()),this::tick);
    }
    private void tick() {
        if(closed||paused||!library.state().enabled())return;
        try {
            // Do not replace a dua being read or advance past entries during a long hover.
            if(popup.isHovered()){timer.schedule(Duration.seconds(1),this::tick);return;}
            library.next().ifPresent(this::show);reschedule();
        }
        catch(RuntimeException e){failed();}
    }
    public void preview(DuaLibrary.Entry entry){if(!closed)show(entry);}
    private void show(DuaLibrary.Entry entry) {
        var i18n=language.get();
        popup.show(new DuaPopup.Content(i18n.text("duaReminder"),entry.text(),source(entry,i18n),i18n.text("duaDismiss"),
                dark.getAsBoolean(),i18n.arabic(),library.state().displaySeconds()));
    }
    public String source(DuaLibrary.Entry entry,I18n i18n) {
        var hadith=library.sunnah().source(entry);
        if(hadith.isPresent()) {
            var source=hadith.get();
            return source.grade(i18n.arabic())+" · "+source.reference(i18n.arabic());
        }
        return library.isQuran(entry)?i18n.text("duaQuran",entry.surah(),entry.ayah()):
                i18n.text("duaPersonal")+(entry.reference().isBlank()?"":" · "+entry.reference());
    }
    public void failed(){if(closed)return;paused=true;timer.cancel();popup.hide();status.set("duaError");}
    @Override public void close(){closed=true;timer.cancel();popup.close();}
}
