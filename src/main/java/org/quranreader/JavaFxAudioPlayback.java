package org.quranreader;

import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import javafx.beans.value.ChangeListener;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.util.Duration;

final class JavaFxAudioPlayback implements AudioPlayback {
    private final MediaPlayer player;
    private ChangeListener<Duration> timeListener;

    JavaFxAudioPlayback(Path path) {
        player = new MediaPlayer(new Media(path.toUri().toString()));
    }

    public void onReady(Runnable callback) { player.setOnReady(callback); }
    public void onEnd(Runnable callback) { player.setOnEndOfMedia(callback); }
    public void onError(Consumer<String> callback) {
        Runnable report = () -> callback.accept(player.getError() == null
                ? "The audio file could not be decoded." : player.getError().getMessage());
        player.setOnError(report);
        player.setOnHalted(report);
        player.getMedia().setOnError(() -> callback.accept("The audio file could not be read."));
        if (player.getError() != null || player.getMedia().getError() != null) report.run();
    }
    public void onTime(DoubleConsumer callback) {
        if (timeListener != null) player.currentTimeProperty().removeListener(timeListener);
        timeListener = (obs, oldTime, time) -> callback.accept(time.toSeconds());
        player.currentTimeProperty().addListener(timeListener);
    }
    public boolean isReady() { return player.getStatus() == MediaPlayer.Status.READY; }
    public double durationSeconds() { return player.getTotalDuration().toSeconds(); }
    public void play() { player.play(); }
    public void pause() { player.pause(); }
    public void seek(double seconds) { player.seek(Duration.seconds(seconds)); }
    public void rate(double rate) { player.setRate(rate); }
    public void range(double start, double end) {
        // Clear the old bounds first so moving to an earlier ayah is always valid.
        player.setStartTime(Duration.ZERO);
        player.setStopTime(Duration.INDEFINITE);
        player.setStopTime(Duration.seconds(end));
        player.setStartTime(Duration.seconds(start));
    }
    public void dispose() {
        player.setOnReady(null);
        player.setOnEndOfMedia(null);
        player.setOnError(null);
        player.setOnHalted(null);
        player.getMedia().setOnError(null);
        if (timeListener != null) player.currentTimeProperty().removeListener(timeListener);
        player.dispose();
    }
}
