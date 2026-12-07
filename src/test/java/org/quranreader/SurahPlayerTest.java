package org.quranreader;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import org.junit.jupiter.api.Test;

class SurahPlayerTest {
    private final List<FakeAudio> audio = new ArrayList<>();
    private final SurahPlayer player = new SurahPlayer(path -> {
        FakeAudio result = new FakeAudio();
        audio.add(result);
        return result;
    });

    private static AudioTrack track(int index) { return new AudioTrack(index, Path.of(index + ".mp3")); }
    private void load(int... indexes) {
        player.setCatalog(java.util.Arrays.stream(indexes).mapToObj(SurahPlayerTest::track).toList(),
                indexes[0] / 1000, -1, 0);
    }

    @Test void reusesAlreadyReadyPreloadAndDisposesPrevious() {
        load(1000, 1001, 1002);
        player.play();
        assertEquals(2, audio.size());
        FakeAudio first = audio.get(0);
        FakeAudio next = audio.get(1);
        first.end.run();
        assertEquals(3, audio.size(), "Only one new preload is needed");
        assertEquals(1, first.disposals);
        assertEquals(1, next.plays, "An already-ready preload must start immediately");
        assertEquals(1001, player.trackProperty().get().index());
        player.close();
        assertTrue(audio.stream().allMatch(item -> item.disposals == 1));
    }

    @Test void waitsForPreloadReadinessAndIgnoresReplacedCallbacks() {
        load(1000, 1001, 1002);
        player.play();
        FakeAudio first = audio.get(0);
        FakeAudio next = audio.get(1);
        next.ready = false;
        first.end.run();
        assertEquals(SurahPlayer.State.LOADING, player.stateProperty().get());
        assertEquals(0, next.plays);
        first.error.accept("Late failure");
        assertEquals(SurahPlayer.State.LOADING, player.stateProperty().get());
        next.ready = true;
        next.onReady.run();
        assertEquals(SurahPlayer.State.PLAYING, player.stateProperty().get());
        assertEquals(1, next.plays);
        first.end.run();
        assertEquals(1001, player.trackProperty().get().index());
        player.close();
    }

    @Test void missingAyahDoesNotSkipTheRestOfTheSurah() {
        load(1000, 1002, 2001);
        player.play();
        audio.get(0).end.run();
        assertEquals(1002, player.trackProperty().get().index());
        audio.get(1).end.run();
        assertEquals(2001, player.trackProperty().get().index());
        player.close();
    }

    @Test void stopsAfterFinalTrackAndDoesNotAdvancePast114() {
        load(114006);
        player.play();
        audio.get(0).end.run();
        assertEquals(SurahPlayer.State.FINISHED, player.stateProperty().get());
        assertFalse(player.canNextProperty().get());
        assertEquals(1, audio.size());
        assertEquals(1, audio.get(0).disposals);
        player.nextAyah();
        assertEquals(1, audio.size());
        player.play();
        assertEquals(2, audio.size());
        assertEquals(0, player.positionProperty().get());
        player.close();
    }

    @Test void selectingAnotherSurahDisposesBothPlayersWithoutAutoplay() {
        load(1000, 1001, 2000);
        player.play();
        player.selectSurah(2);
        assertTrue(audio.stream().allMatch(item -> item.disposals == 1));
        assertEquals(2000, player.trackProperty().get().index());
        assertEquals(SurahPlayer.State.READY, player.stateProperty().get());
        assertEquals(2, audio.size());
        player.close();
    }

    @Test void changingReciterClearsSelectionAndIgnoresOldEvents() {
        load(1000, 1001);
        player.play();
        player.beginLoading();
        audio.get(0).end.run();
        audio.get(0).onReady.run();
        assertNull(player.trackProperty().get());
        assertFalse(player.canPlayProperty().get());
        assertEquals(SurahPlayer.State.LOADING, player.stateProperty().get());
        assertTrue(audio.stream().allMatch(item -> item.disposals == 1));
        player.close();
    }

    @Test void errorsStopWithoutRecursiveRetriesAndAllowManualRetry() {
        load(1000, 1001);
        player.play();
        audio.get(0).error.accept("Corrupt file");
        assertEquals(SurahPlayer.State.ERROR, player.stateProperty().get());
        assertEquals(2, audio.size());
        assertTrue(audio.stream().allMatch(item -> item.disposals == 1));
        assertTrue(player.canPlayProperty().get());
        player.play();
        assertEquals(SurahPlayer.State.PLAYING, player.stateProperty().get());
        player.close();
    }

    @Test void failedPreloadDoesNotStopCurrentAudio() {
        load(1000, 1001);
        player.play();
        audio.get(1).error.accept("Bad preload");
        assertEquals(SurahPlayer.State.PLAYING, player.stateProperty().get());
        assertEquals(1, audio.get(1).disposals);
        audio.get(0).end.run();
        assertEquals(3, audio.size());
        assertEquals(1001, player.trackProperty().get().index());
        player.close();
    }

    @Test void constructorFailureIsReportedOnlyOnce() {
        int[] attempts = {0};
        var failing = new SurahPlayer(path -> { attempts[0]++; throw new IllegalArgumentException("Invalid audio"); });
        failing.setCatalog(List.of(track(1001)), 1, -1, 0);
        failing.play();
        assertEquals(1, attempts[0]);
        assertEquals(SurahPlayer.State.ERROR, failing.stateProperty().get());
        failing.close();
    }

    @Test void restoresPausedPositionAndClampsSeeking() {
        player.setCatalog(List.of(track(1000), track(1001)), 1, 1001, 12.5);
        assertEquals(0, audio.size(), "Restoring a bookmark must not autoplay");
        assertEquals(12.5, player.positionProperty().get());
        player.play();
        assertEquals(12.5, audio.get(0).seek);
        player.pause();
        assertEquals(1, audio.get(0).pauses);
        player.seek(500);
        assertEquals(60, audio.get(0).seek);
        player.seek(-5);
        assertEquals(0, audio.get(0).seek);
        player.seek(Double.NaN);
        assertEquals(0, audio.get(0).seek);
        player.play();
        assertEquals(1, audio.size());
        assertEquals(2, audio.get(0).plays);
        player.close();
    }

    @Test void missingBookmarkFallsBackToFirstAvailableTrack() {
        player.setCatalog(List.of(track(1002)), 1, 1001, 25);
        assertEquals(1002, player.trackProperty().get().index());
        assertEquals(0, player.positionProperty().get());
        player.selectSurah(2);
        assertNull(player.trackProperty().get());
        assertFalse(player.canPlayProperty().get());
        player.close();
    }

    @Test void navigationAndCloseHaveSafeBounds() {
        player.previousAyah();
        player.nextAyah();
        player.play();
        assertTrue(audio.isEmpty());
        load(1000, 1001);
        player.previousAyah();
        assertTrue(audio.isEmpty());
        player.nextAyah();
        assertEquals(1001, player.trackProperty().get().index());
        player.previousAyah();
        assertEquals(1000, player.trackProperty().get().index());
        player.close();
        player.close();
        audio.get(1).end.run();
        assertTrue(audio.stream().allMatch(item -> item.disposals == 1));
        assertFalse(player.canPlayProperty().get());
    }

    private static final class FakeAudio implements AudioPlayback {
        boolean ready = true;
        Runnable onReady = () -> { };
        Runnable end = () -> { };
        Consumer<String> error = value -> { };
        DoubleConsumer time = value -> { };
        int plays, pauses, disposals;
        double seek;
        public void onReady(Runnable callback) { onReady = callback; }
        public void onEnd(Runnable callback) { end = callback; }
        public void onError(Consumer<String> callback) { error = callback; }
        public void onTime(DoubleConsumer callback) { time = callback; }
        public boolean isReady() { return ready; }
        public double durationSeconds() { return 60; }
        public void play() { plays++; }
        public void pause() { pauses++; }
        public void seek(double seconds) { seek = seconds; }
        public void dispose() { disposals++; }
    }
}
