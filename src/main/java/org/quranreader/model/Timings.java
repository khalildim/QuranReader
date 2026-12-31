package org.quranreader.model;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.HashMap;

public record Timings(List<Timing> entries, boolean complete) {
    public static final Timings EMPTY = new Timings(List.of(), false);
    public Timings { entries = entries.stream().sorted(Comparator.comparingLong(Timing::startMs)).toList(); }
    public int ayahAt(double seconds) {
        long time = (long) (seconds * 1000);
        int low = 0, high = entries.size() - 1, match = -1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            if (entries.get(mid).startMs() <= time) { match = mid; low = mid + 1; }
            else high = mid - 1;
        }
        if (match < 0) return 0;
        Timing timing = entries.get(match);
        return time < timing.endMs() ? Math.max(0, timing.ayah()) : 0;
    }
    public Optional<Timing> range(int ayah) {
        Timing result=null;
        for(var timing:entries)if(timing.ayah()==ayah)result=merge(result,timing);
        return Optional.ofNullable(result);
    }
    /** Build once when loading audio; a repeated ayah can have several timing segments. */
    public Map<Integer,Timing> ranges() {
        var result=new HashMap<Integer,Timing>();
        for(var timing:entries)result.merge(timing.ayah(),timing,Timings::merge);
        return Map.copyOf(result);
    }
    private static Timing merge(Timing previous,Timing next) {
        return previous==null?next:new Timing(next.ayah(),Math.min(previous.startMs(),next.startMs()),Math.max(previous.endMs(),next.endMs()));
    }
}
