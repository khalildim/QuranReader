package org.quranreader.model;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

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
        var matches = entries.stream().filter(t -> t.ayah() == ayah).toList();
        if (matches.isEmpty()) return Optional.empty();
        return Optional.of(new Timing(ayah, matches.getFirst().startMs(),
                matches.stream().mapToLong(Timing::endMs).max().orElseThrow()));
    }
}
