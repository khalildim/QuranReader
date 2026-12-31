package org.quranreader;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.quranreader.model.*;
import org.quranreader.net.Mp3QuranClient;

class TimingIndexTest {
    @Test void disjointSegmentsKeepTheirEntireRangeAndCacheIsReplacedOnLoad() {
        var timings=new Timings(List.of(new Timing(1,2500,3000),new Timing(2,3100,5000),new Timing(1,1000,2000)),true);
        var restored=Mp3QuranClient.JSON.fromJson(Mp3QuranClient.JSON.toJson(timings),Timings.class);
        assertEquals(timings,restored);
        try(var player=new SurahPlayer()) {
            player.load(Path.of("unused.mp3"),restored,0);
            assertEquals(new Timing(1,1000,3000),player.range(1).orElseThrow());
            assertTrue(player.range(3).isEmpty());
            player.load(null,Timings.EMPTY,0);assertTrue(player.range(1).isEmpty());
        }
    }
}
