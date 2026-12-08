package org.quranreader;
import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.util.*;
import java.util.function.*;
import org.junit.jupiter.api.Test;
import org.quranreader.model.*;

class SurahPlayerTest {
    private final List<FakeAudio> audio=new ArrayList<>();
    private final SurahPlayer player=new SurahPlayer(path -> {var a=new FakeAudio();audio.add(a);return a;});
    private final Timings timings=new Timings(List.of(new Timing(1,1000,5000),new Timing(2,6000,10000)),true);
    private void load(){player.load(Path.of("001.mp3"),timings,0);}
    @Test void restorationDoesNotAutoplayAndUsesOnePlayer(){
        player.load(Path.of("001.mp3"),timings,3);assertTrue(audio.isEmpty());
        player.play();assertEquals(1,audio.size());assertEquals(3,audio.getFirst().seek);
        player.pause();player.play();assertEquals(1,audio.size());player.close();assertEquals(1,audio.getFirst().disposals);
    }
    @Test void callbacksFromReplacedMediaCannotChangeState(){
        load();player.play();var old=audio.getFirst();
        player.load(Path.of("002.mp3"),timings,0);old.end.run();old.error.accept("Late failure");old.time.accept(40);
        assertEquals(SurahPlayer.State.READY,player.stateProperty().get());assertEquals(0,player.positionProperty().get());
        assertEquals(1,old.disposals);player.close();
    }
    @Test void pauseAndSpeedAreApplied(){
        load();player.speed(1.5);player.play();assertEquals(1.5,audio.getFirst().rate);
        player.pause();assertEquals(SurahPlayer.State.PAUSED,player.stateProperty().get());
        assertThrows(IllegalArgumentException.class,() -> player.speed(Double.NaN));player.close();
    }
    @Test void timedAyahRepeatsExactlyTwiceAtMediaBoundaries(){
        load();player.repeat(SurahPlayer.Scope.AYAH,2,2);player.play();
        var a=audio.getFirst();assertEquals(6,a.start);assertEquals(10,a.stop);
        a.end.run();assertEquals(SurahPlayer.State.PLAYING,player.stateProperty().get());assertEquals(6,a.seek);
        a.end.run();assertEquals(SurahPlayer.State.FINISHED,player.stateProperty().get());assertEquals(2,a.plays);
        player.close();
    }
    @Test void infiniteRepeatStopsWhenUserPauses(){
        load();player.repeat(SurahPlayer.Scope.SURAH,0,1);player.play();
        for(int i=0;i<5;i++)audio.getFirst().end.run();
        assertEquals(6,audio.getFirst().plays);player.pause();assertEquals(SurahPlayer.State.PAUSED,player.stateProperty().get());player.close();
    }
    @Test void unavailableAyahTimingDoesNotEnableAyahRepeat(){
        player.load(Path.of("001.mp3"),Timings.EMPTY,0);
        assertFalse(player.repeat(SurahPlayer.Scope.AYAH,2,1));assertEquals(SurahPlayer.Scope.SURAH,player.scope());player.close();
    }
    @Test void seekingDoesNotCountSkippedAudio(){
        load();player.play();var a=audio.getFirst();
        a.time.accept(0);a.time.accept(1);a.time.accept(2);
        player.seek(50);a.time.accept(50);a.time.accept(51);
        assertEquals(3,player.coverage().seconds(),.001);player.close();
    }
    @Test void repeatDoesNotDoubleCountListeningCoverage(){
        load();player.play();var a=audio.getFirst();
        a.time.accept(0);a.time.accept(1);a.time.accept(2);
        player.seek(0);a.time.accept(0);a.time.accept(1);a.time.accept(2);
        assertEquals(2,player.coverage().seconds(),.001);player.close();
    }
    @Test void highlightingUsesAudioTimeAtAnyPlaybackRate(){
        load();player.speed(2);player.play();
        audio.getFirst().time.accept(3);assertEquals(1,player.ayahProperty().get());
        audio.getFirst().time.accept(5.5);assertEquals(0,player.ayahProperty().get());
        audio.getFirst().time.accept(7);assertEquals(2,player.ayahProperty().get());player.close();
    }
    @Test void failedMediaIsDisposedAndCanBeRetried(){
        load();player.play();audio.getFirst().error.accept("Bad MP3");
        assertEquals(SurahPlayer.State.ERROR,player.stateProperty().get());assertEquals(1,audio.getFirst().disposals);
        player.play();assertEquals(2,audio.size());player.close();
    }
    @Test void completionOnlyAdvancesAfterSurahRepeatCount(){
        int[] finished={0};player.onFinished(() -> finished[0]++);
        load();player.repeat(SurahPlayer.Scope.SURAH,2,1);player.play();
        audio.getFirst().end.run();assertEquals(0,finished[0]);
        audio.getFirst().end.run();assertEquals(1,finished[0]);player.close();
    }
    @Test void lateReadyAfterCloseDoesNotRestartPlayback(){
        var waiting=new FakeAudio();waiting.ready=false;
        var p=new SurahPlayer(path -> waiting);p.load(Path.of("1.mp3"),Timings.EMPTY,0);p.play();p.close();waiting.onReady.run();
        assertEquals(0,waiting.plays);assertEquals(1,waiting.disposals);
    }
    private static class FakeAudio implements AudioPlayback {
        boolean ready=true;int plays,disposals;double seek,rate,start,stop;
        Runnable onReady=()->{},end=()->{};Consumer<String>error=s->{};DoubleConsumer time=d->{};
        public void onReady(Runnable r){onReady=r;}public void onEnd(Runnable r){end=r;}
        public void onError(Consumer<String>c){error=c;}public void onTime(DoubleConsumer c){time=c;}
        public boolean isReady(){return ready;}public double durationSeconds(){return 60;}
        public void play(){plays++;}public void pause(){}public void seek(double d){seek=d;}
        public void rate(double d){rate=d;}public void range(double a,double b){start=a;stop=b;}
        public void dispose(){disposals++;}
    }
}
