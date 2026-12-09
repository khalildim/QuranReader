package org.quranreader.ui;

import java.nio.file.Path;
import java.util.concurrent.*;
import java.util.function.Consumer;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.beans.property.*;
import javafx.util.Duration;
import org.quranreader.AppInfo;
import org.quranreader.data.*;
import org.quranreader.net.*;

/** All state transitions occur on the FX thread; network and hashing run in the background. */
public final class UpdateController implements AutoCloseable {
    public enum State { IDLE, CHECKING, CURRENT, NO_RELEASE, AVAILABLE, DOWNLOADING, READY, VERIFYING, ERROR }
    private final Store store;
    private final AppPaths paths;
    private final UpdateClient client;
    private final ExecutorService executor;
    private final ObjectProperty<State> state = new SimpleObjectProperty<>(State.IDLE);
    private final StringProperty version = new SimpleStringProperty("");
    private final DoubleProperty progress = new SimpleDoubleProperty(-1);
    private final BooleanProperty automatic = new SimpleBooleanProperty();
    private final Timeline timer;
    private UpdateClient.Release release;
    private Path installer;
    private Future<?> request;
    private long generation;
    private boolean closed;

    public UpdateController(Store store, AppPaths paths, ExecutorService executor) {
        this.store = store; this.paths = paths; this.executor = executor;
        client = new UpdateClient(AppInfo.releaseRepository());
        automatic.set(Boolean.parseBoolean(store.getPreference("automaticUpdates", "true")));
        automatic.addListener((o, old, value) -> {
            store.setPreference("automaticUpdates", value.toString());
            if (value) check(); else if (busy() && state.get() != State.VERIFYING) cancel();
        });
        timer = new Timeline(new KeyFrame(Duration.hours(24), e -> { if (automatic.get()) check(); }));
        timer.setCycleCount(Timeline.INDEFINITE);
    }
    public void start() { timer.play(); if (automatic.get()) check(); }
    public ReadOnlyObjectProperty<State> stateProperty() { return state; }
    public ReadOnlyStringProperty versionProperty() { return version; }
    public ReadOnlyDoubleProperty progressProperty() { return progress; }
    public BooleanProperty automaticProperty() { return automatic; }
    public boolean busy() { return state.get() == State.CHECKING || state.get() == State.DOWNLOADING || state.get() == State.VERIFYING; }
    public void check() {
        if (closed || busy() || state.get() == State.READY) return;
        long id = ++generation;
        state.set(State.CHECKING); progress.set(-1); release = null; installer = null;
        request = executor.submit(() -> {
            try {
                var latest = client.latest();
                later(id, () -> {
                    if (latest.isEmpty()) { state.set(State.NO_RELEASE); return; }
                    release = latest.get(); version.set(release.version().toString());
                    if (release.version().compareTo(ReleaseVersion.parse(AppInfo.version())) <= 0) state.set(State.CURRENT);
                    else { state.set(State.AVAILABLE); if (automatic.get()) download(); }
                });
            } catch (Exception e) { later(id, () -> state.set(State.ERROR)); }
        });
    }
    public void download() {
        if (closed || busy() || release == null || state.get() != State.AVAILABLE) return;
        long id = ++generation;
        var selected = release;
        state.set(State.DOWNLOADING); progress.set(0);
        request = executor.submit(() -> {
            try {
                Path result = client.download(selected, paths.updates(), p -> later(id, () -> progress.set(p)));
                later(id, () -> { installer = result; state.set(State.READY); });
            } catch (Exception e) { later(id, () -> state.set(State.ERROR)); }
        });
    }
    public void cancel() {
        if (state.get() == State.VERIFYING) return;
        ++generation;
        if (request != null) request.cancel(true);
        state.set(release != null && release.version().compareTo(ReleaseVersion.parse(AppInfo.version())) > 0 ? State.AVAILABLE : State.IDLE);
        progress.set(-1);
    }
    public void install(Consumer<Path> launch) {
        if (closed || state.get() != State.READY) return;
        long id = ++generation;
        state.set(State.VERIFYING);
        var selected = release; var file = installer;
        request = executor.submit(() -> {
            try {
                UpdateClient.verify(selected, file);
                later(id, () -> {
                    try { launch.accept(file); }
                    catch (RuntimeException e) { state.set(State.ERROR); }
                });
            } catch (Exception e) { later(id, () -> state.set(State.ERROR)); }
        });
    }
    private void later(long id, Runnable action) { Platform.runLater(() -> { if (!closed && id == generation) action.run(); }); }
    @Override public void close() {
        closed = true; ++generation; timer.stop();
        if (request != null) request.cancel(true);
    }
}
