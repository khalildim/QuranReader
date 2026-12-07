package org.quranreader;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Function;
import javafx.beans.property.*;

/** All methods are called on the JavaFX application thread. */
public final class SurahPlayer implements AutoCloseable {
    public enum State { IDLE, LOADING, READY, PLAYING, PAUSED, ERROR, FINISHED }

    private final Function<Path, AudioPlayback> factory;
    private final ReadOnlyObjectWrapper<State> state = new ReadOnlyObjectWrapper<>(State.IDLE);
    private final ReadOnlyObjectWrapper<AudioTrack> track = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyStringWrapper message = new ReadOnlyStringWrapper("Select a reciter and surah.");
    private final ReadOnlyDoubleWrapper position = new ReadOnlyDoubleWrapper(0);
    private final ReadOnlyDoubleWrapper duration = new ReadOnlyDoubleWrapper(0);
    private final ReadOnlyBooleanWrapper canPlay = new ReadOnlyBooleanWrapper(false);
    private final ReadOnlyBooleanWrapper canPrevious = new ReadOnlyBooleanWrapper(false);
    private final ReadOnlyBooleanWrapper canNext = new ReadOnlyBooleanWrapper(false);
    private List<AudioTrack> catalog = List.of();
    private int cursor = -1;
    private AudioPlayback current;
    private AudioPlayback preloaded;
    private int preloadedCursor = -1;
    private boolean currentReady;
    private boolean closed;

    public SurahPlayer() { this(JavaFxAudioPlayback::new); }
    SurahPlayer(Function<Path, AudioPlayback> factory) { this.factory = factory; }

    public ReadOnlyObjectProperty<State> stateProperty() { return state.getReadOnlyProperty(); }
    public ReadOnlyObjectProperty<AudioTrack> trackProperty() { return track.getReadOnlyProperty(); }
    public ReadOnlyStringProperty messageProperty() { return message.getReadOnlyProperty(); }
    public ReadOnlyDoubleProperty positionProperty() { return position.getReadOnlyProperty(); }
    public ReadOnlyDoubleProperty durationProperty() { return duration.getReadOnlyProperty(); }
    public ReadOnlyBooleanProperty canPlayProperty() { return canPlay.getReadOnlyProperty(); }
    public ReadOnlyBooleanProperty canPreviousProperty() { return canPrevious.getReadOnlyProperty(); }
    public ReadOnlyBooleanProperty canNextProperty() { return canNext.getReadOnlyProperty(); }

    public void beginLoading() {
        clear();
        update(State.LOADING, "Finding available audio…");
    }

    public void setCatalog(List<AudioTrack> tracks, int surah, int savedIndex, double savedSeconds) {
        if (closed) return;
        catalog = List.copyOf(tracks);
        selectSurah(surah);
        for (int i = 0; i < catalog.size(); i++) {
            if (catalog.get(i).index() == savedIndex && catalog.get(i).surah() == surah) {
                selectTrack(i);
                position.set(Double.isFinite(savedSeconds) ? Math.max(0, savedSeconds) : 0);
                update(State.READY, "Saved position restored. Press Play to continue.");
                break;
            }
        }
    }

    public void selectSurah(int number) {
        if (closed) return;
        releasePlayers();
        cursor = -1;
        track.set(null);
        position.set(0);
        duration.set(0);
        for (int i = 0; i < catalog.size(); i++) {
            if (catalog.get(i).surah() == number) {
                selectTrack(i);
                update(State.READY, "Ready to play.");
                return;
            }
        }
        update(State.IDLE, catalog.isEmpty() ? "Select a reciter and surah."
                : "No audio for this surah in the selected reciter’s folder.");
    }

    public void play() {
        if (closed || cursor < 0 || state.get() == State.LOADING) return;
        if (current != null && currentReady) {
            try {
                current.play();
                update(State.PLAYING, "Playing");
            } catch (RuntimeException e) { fail(e.getMessage()); }
        } else {
            startTrack(cursor, state.get() == State.FINISHED ? 0 : position.get());
        }
    }

    public void pause() {
        if (current == null || state.get() != State.PLAYING) return;
        try {
            current.pause();
            update(State.PAUSED, "Paused");
        } catch (RuntimeException e) { fail(e.getMessage()); }
    }

    public void nextAyah() {
        if (!closed && cursor >= 0 && cursor + 1 < catalog.size()) startTrack(cursor + 1, 0);
    }

    public void previousAyah() {
        if (!closed && cursor > 0) startTrack(cursor - 1, 0);
    }

    public void seek(double seconds) {
        if (current == null || !currentReady || !Double.isFinite(seconds) || duration.get() <= 0) return;
        double target = Math.max(0, Math.min(seconds, duration.get()));
        try {
            current.seek(target);
            position.set(target);
        } catch (RuntimeException e) { fail(e.getMessage()); }
    }

    private void selectTrack(int index) {
        cursor = index;
        position.set(0);
        duration.set(0);
        track.set(catalog.get(index));
    }

    private void startTrack(int index, double resumeSeconds) {
        AudioPlayback reuse = preloadedCursor == index ? preloaded : null;
        if (reuse != null) {
            preloaded = null;
            preloadedCursor = -1;
        }
        releasePlayers();
        selectTrack(index);
        position.set(resumeSeconds);
        update(State.LOADING, "Loading audio…");
        try {
            AudioPlayback active = reuse != null ? reuse : factory.apply(track.get().path());
            current = active;
            currentReady = false;
            active.onReady(() -> ready(active, resumeSeconds));
            active.onEnd(() -> {
                if (current != active || closed) return;
                if (cursor + 1 < catalog.size()) {
                    startTrack(cursor + 1, 0);
                } else {
                    releasePlayers();
                    position.set(duration.get());
                    update(State.FINISHED, "Finished the available recitation.");
                }
            });
            active.onTime(seconds -> {
                if (current == active && Double.isFinite(seconds)) position.set(Math.max(0, seconds));
            });
            active.onError(error -> {
                if (current == active) fail("Cannot play " + track.get().path().getFileName() + ": " + error);
            });
            if (current == active && active.isReady()) ready(active, resumeSeconds);
        } catch (RuntimeException e) { fail("Cannot open audio: " + e.getMessage()); }
    }

    private void ready(AudioPlayback active, double resumeSeconds) {
        if (current != active || currentReady || closed) return;
        currentReady = true;
        try {
            double length = active.durationSeconds();
            duration.set(Double.isFinite(length) && length > 0 ? length : 0);
            // A saved position at the exact end should replay the track.
            double resume = duration.get() > 0 && resumeSeconds < duration.get() ? resumeSeconds : 0;
            if (resume > 0) active.seek(resume);
            position.set(resume);
            active.play();
            update(State.PLAYING, "Playing");
            preloadNext();
        } catch (RuntimeException e) { fail(e.getMessage()); }
    }

    private void preloadNext() {
        if (cursor + 1 >= catalog.size()) return;
        try {
            AudioPlayback pending = factory.apply(catalog.get(cursor + 1).path());
            preloaded = pending;
            preloadedCursor = cursor + 1;
            pending.onError(error -> {
                if (preloaded == pending) {
                    preloaded = null;
                    preloadedCursor = -1;
                    pending.dispose();
                }
            });
        } catch (RuntimeException ignored) {
            // Report any failure when this track is selected; do not interrupt current audio.
            releasePreloaded();
        }
    }

    public void fail(String error) {
        if (closed) return;
        releasePlayers();
        update(State.ERROR, error == null ? "Audio could not be played." : error);
    }

    private void update(State value, String text) {
        state.set(value);
        message.set(text);
        canPlay.set(!closed && cursor >= 0 && value != State.LOADING && value != State.PLAYING);
        canPrevious.set(!closed && cursor > 0);
        canNext.set(!closed && cursor >= 0 && cursor + 1 < catalog.size());
    }

    private void releasePreloaded() {
        AudioPlayback old = preloaded;
        preloaded = null;
        preloadedCursor = -1;
        if (old != null) old.dispose();
    }

    private void releasePlayers() {
        AudioPlayback old = current;
        current = null;
        currentReady = false;
        if (old != null) old.dispose();
        releasePreloaded();
    }

    private void clear() {
        releasePlayers();
        catalog = List.of();
        cursor = -1;
        track.set(null);
        position.set(0);
        duration.set(0);
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        clear();
        update(State.IDLE, "Stopped");
    }
}
