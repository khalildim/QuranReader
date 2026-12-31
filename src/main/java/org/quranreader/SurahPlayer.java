package org.quranreader;

import java.nio.file.Path;
import java.util.function.*;
import javafx.beans.property.*;
import org.quranreader.data.Coverage;
import org.quranreader.model.*;

/** A single full-surah player. Media boundaries, not UI timers, control ayah repetition. */
public final class SurahPlayer implements AutoCloseable {
    public enum State { EMPTY, READY, LOADING, PLAYING, PAUSED, FINISHED, ERROR }
    public enum Scope { SURAH, AYAH }
    private final Function<Path,AudioPlayback> factory;
    private final ReadOnlyObjectWrapper<State> state=new ReadOnlyObjectWrapper<>(State.EMPTY);
    private final ReadOnlyDoubleWrapper position=new ReadOnlyDoubleWrapper();
    private final ReadOnlyDoubleWrapper duration=new ReadOnlyDoubleWrapper();
    private final ReadOnlyIntegerWrapper ayah=new ReadOnlyIntegerWrapper();
    private final ReadOnlyStringWrapper error=new ReadOnlyStringWrapper("");
    private final Coverage heard=new Coverage();
    private AudioPlayback active;
    private Path file;
    private Timings timings=Timings.EMPTY;
    private java.util.Map<Integer,Timing> ranges=java.util.Map.of();
    private boolean ready,closed;
    private double speed=1,lastSample=-1,rangeStart,rangeEnd;
    private int repeat=1,remaining=1,selectedAyah=1;
    private Scope scope=Scope.SURAH;
    private Runnable onFinished=() -> {};
    public SurahPlayer() { this(JavaFxAudioPlayback::new); }
    SurahPlayer(Function<Path,AudioPlayback> factory) { this.factory=factory; }
    public ReadOnlyObjectProperty<State> stateProperty(){return state.getReadOnlyProperty();}
    public ReadOnlyDoubleProperty positionProperty(){return position.getReadOnlyProperty();}
    public ReadOnlyDoubleProperty durationProperty(){return duration.getReadOnlyProperty();}
    public ReadOnlyIntegerProperty ayahProperty(){return ayah.getReadOnlyProperty();}
    public ReadOnlyStringProperty errorProperty(){return error.getReadOnlyProperty();}
    public Timings timings(){return timings;}
    public java.util.Optional<Timing> range(int ayah){return java.util.Optional.ofNullable(ranges.get(ayah));}
    public Coverage coverage(){return heard;}
    public Scope scope(){return scope;}
    public int repeatCount(){return repeat;}
    public void onFinished(Runnable listener){onFinished=listener;}
    public void load(Path path,Timings timestamps,double resume) {
        load(path,timestamps,resume,0);
    }
    public void load(Path path,Timings timestamps,double resume,double knownDuration) {
        release();
        file=path;timings=timestamps;ranges=timestamps.ranges();scope=Scope.SURAH;selectedAyah=1;
        position.set(Double.isFinite(resume)?Math.max(0,resume):0);
        duration.set(Double.isFinite(knownDuration)?Math.max(0,knownDuration):0);
        ayah.set(0);error.set("");remaining=repeat;heard.drain();
        state.set(path==null?State.EMPTY:State.READY);
    }
    public void play() {
        if(closed||file==null||state.get()==State.LOADING) return;
        try {
            if(active!=null&&ready) {
                if(state.get()==State.FINISHED) { remaining=repeat;active.seek(rangeStart);position.set(rangeStart); }
                lastSample=-1;active.play();state.set(State.PLAYING);return;
            }
            state.set(State.LOADING);
            AudioPlayback media=factory.apply(file);active=media;ready=false;
            media.onReady(() -> ready(media));
            media.onTime(seconds -> time(media,seconds));
            media.onEnd(() -> ended(media));
            media.onError(message -> {if(active==media) fail(message);});
            if(active==media&&media.isReady()) ready(media);
        } catch(RuntimeException e) {fail(e.getMessage());}
    }
    private void ready(AudioPlayback media) {
        if(active!=media||ready||closed) return;
        ready=true;
        try {
            double length=media.durationSeconds();
            if(!Double.isFinite(length)||length<=0) {fail("The audio duration could not be read.");return;}
            duration.set(length);
            configureRange();
            double resume=position.get();
            if(resume<rangeStart||resume>=rangeEnd) resume=rangeStart;
            media.seek(resume);media.rate(speed);position.set(resume);
            lastSample=-1;media.play();state.set(State.PLAYING);
        } catch(RuntimeException e){fail(e.getMessage());}
    }
    private void time(AudioPlayback media,double seconds) {
        if(active!=media||state.get()==State.FINISHED||!Double.isFinite(seconds)||seconds<0) return;
        if(ready)seconds=Math.min(seconds,rangeEnd);
        if(state.get()==State.PLAYING&&lastSample>=0) {
            double delta=seconds-lastSample;
            if(delta>0&&delta<=2.5*speed) heard.add(lastSample,seconds);
        }
        lastSample=state.get()==State.PLAYING?seconds:-1;
        position.set(seconds);ayah.set(timings.ayahAt(seconds));
    }
    private void ended(AudioPlayback media) {
        if(active!=media||closed) return;
        if(lastSample>=0&&rangeEnd-lastSample>=0&&rangeEnd-lastSample<=2.5*speed) heard.add(lastSample,rangeEnd);
        lastSample=-1;
        if(repeat==0||remaining>1) {
            if(remaining>1)remaining--;
            media.seek(rangeStart);position.set(rangeStart);media.play();
        } else {
            position.set(rangeEnd);ayah.set(0);state.set(State.FINISHED);
            if(scope==Scope.SURAH) onFinished.run();
        }
    }
    public void pause() {
        if(active==null||state.get()!=State.PLAYING)return;
        active.pause();lastSample=-1;state.set(State.PAUSED);
    }
    public void seek(double seconds) {
        if(!Double.isFinite(seconds)||file==null)return;
        lastSample=-1;
        double target=Math.max(0,seconds);
        if(ready) {
            target=Math.max(rangeStart,Math.min(target,rangeEnd));
            active.seek(target);
        }
        position.set(target);ayah.set(timings.ayahAt(target));
        if(state.get()==State.FINISHED)state.set(State.PAUSED);
    }
    public void speed(double rate) {
        if(!Double.isFinite(rate)||rate<.5||rate>2)throw new IllegalArgumentException("Invalid playback speed");
        speed=rate;lastSample=-1;if(active!=null)active.rate(rate);
    }
    public boolean repeat(Scope newScope,int count,int selected) {
        if(count!=0&&count!=1&&count!=2)throw new IllegalArgumentException("Invalid repeat count");
        if(newScope==Scope.AYAH&&range(selected).isEmpty())return false;
        scope=newScope;repeat=count;remaining=count;selectedAyah=selected;
        if(ready) {
            configureRange();
            if(position.get()<rangeStart||position.get()>=rangeEnd)seek(rangeStart);
        }
        return true;
    }
    public void jumpToAyah(int number) {
        range(number).ifPresent(range -> {
            selectedAyah=number;remaining=repeat;
            if(ready&&scope==Scope.AYAH)configureRange();
            seek(range.startMs()/1000d);
        });
    }
    private void configureRange() {
        rangeStart=0;rangeEnd=duration.get();
        if(scope==Scope.AYAH) {
            var range=range(selectedAyah);
            if(range.isPresent()) {
                rangeStart=range.get().startMs()/1000d;
                rangeEnd=Math.min(duration.get(),range.get().endMs()/1000d);
            }
        }
        if(rangeEnd<=rangeStart) {scope=Scope.SURAH;rangeStart=0;rangeEnd=duration.get();}
        active.range(rangeStart,rangeEnd);
    }
    public void fail(String message) {
        release();error.set(message==null?"Playback failed":message);state.set(State.ERROR);
    }
    private void release() {
        AudioPlayback old=active;active=null;ready=false;lastSample=-1;
        if(old!=null)old.dispose();
    }
    @Override public void close() {
        if(closed)return;closed=true;release();state.set(State.EMPTY);
    }
}
