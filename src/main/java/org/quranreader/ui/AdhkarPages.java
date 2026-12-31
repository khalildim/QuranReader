package org.quranreader.ui;

import org.quranreader.data.Adhkar;

/** What the application needs from an adhkar page, whichever design draws it. */
public interface AdhkarPages extends AutoCloseable {
    void open(Adhkar.Period period);
    void settingsChanged();
    @Override void close();
}
