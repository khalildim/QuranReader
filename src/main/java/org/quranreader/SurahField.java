package org.quranreader;

import java.util.List;
import models.Surah;

public final class SurahField extends SearchableList<Surah> {
    public SurahField(List<Surah> surahs) {
        super("Surahs", "Search by name or number…", surahs, Surah::getName);
    }
}
