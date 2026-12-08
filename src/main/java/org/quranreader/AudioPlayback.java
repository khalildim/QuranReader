package org.quranreader;

import java.util.function.DoubleConsumer;
import java.util.function.Consumer;

/** Small seam for testing playback lifetimes without an audio device. */
interface AudioPlayback {
    void onReady(Runnable callback);
    void onEnd(Runnable callback);
    void onError(Consumer<String> callback);
    void onTime(DoubleConsumer callback);
    boolean isReady();
    double durationSeconds();
    void play();
    void pause();
    void seek(double seconds);
    void rate(double rate);
    void range(double start, double end);
    void dispose();
}
