package org.quranreader;

import java.util.List;
import models.Reciter;

public final class ReciterField extends SearchableList<Reciter> {
    public ReciterField(List<Reciter> reciters) {
        super("Reciters", "Search reciters…", reciters, reciter -> reciter.getName() + " " + reciter.getId());
    }
}
