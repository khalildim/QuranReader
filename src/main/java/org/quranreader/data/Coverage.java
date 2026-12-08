package org.quranreader.data;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Union of actually heard media-time intervals. Seeking and repeating cannot inflate completion. */
public final class Coverage {
    public record Span(double start, double end) { }
    private final List<Span> spans = new ArrayList<>();
    public Coverage() { }
    public Coverage(List<Span> existing) { existing.forEach(s -> add(s.start(), s.end())); }
    public void add(double start, double end) {
        if (!Double.isFinite(start) || !Double.isFinite(end) || start < 0 || end <= start) return;
        spans.add(new Span(start, end));
        spans.sort(Comparator.comparingDouble(Span::start));
        var merged = new ArrayList<Span>();
        for (var s : spans) {
            if (merged.isEmpty() || s.start() > merged.getLast().end() + .05) merged.add(s);
            else {
                var old = merged.removeLast();
                merged.add(new Span(old.start(), Math.max(old.end(), s.end())));
            }
        }
        spans.clear(); spans.addAll(merged);
    }
    public double seconds() { return spans.stream().mapToDouble(s -> s.end() - s.start()).sum(); }
    public List<Span> spans() { return List.copyOf(spans); }
    public List<Span> drain() { var result = spans(); spans.clear(); return result; }
}
