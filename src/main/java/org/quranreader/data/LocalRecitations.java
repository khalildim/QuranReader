package org.quranreader.data;

import java.util.*;
import org.quranreader.model.Download;
import org.quranreader.model.Recitation;

/** Local availability is determined only by completed, verified downloads. */
public final class LocalRecitations {
    private LocalRecitations() { }

    public static List<Integer> surahs(String code, Collection<Download> downloads) {
        return downloads.stream().filter(d -> d.ready() && d.code().equals(code))
                .map(Download::surah).distinct().sorted().toList();
    }

    public static List<Recitation> available(List<Recitation> catalogue, Collection<Download> downloads) {
        var codes = new HashSet<String>();
        downloads.stream().filter(Download::ready).forEach(d -> codes.add(d.code()));
        return catalogue.stream().filter(r -> codes.contains(r.code())).toList();
    }

    public static int startingSurah(String code, int current, Collection<Download> downloads,
                                    List<Store.Progress> history) {
        var local = surahs(code, downloads);
        if (local.contains(current)) return current;
        return history.stream().filter(p -> p.code().equals(code) && local.contains(p.surah()))
                .max(Comparator.comparingLong(Store.Progress::updated)).map(Store.Progress::surah)
                .orElse(local.isEmpty() ? current : local.getFirst());
    }

    /** A provider removing a catalogue entry must not hide recordings already on disk. */
    public static List<Recitation> merge(List<Recitation> fresh, List<Recitation> cached,
                                         Collection<Download> downloads) {
        var result = new LinkedHashMap<String, Recitation>();
        fresh.forEach(r -> result.put(r.code(), r));
        available(cached, downloads).forEach(r -> result.putIfAbsent(r.code(), r));
        return List.copyOf(result.values());
    }
}
