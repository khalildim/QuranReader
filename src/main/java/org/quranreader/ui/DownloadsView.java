package org.quranreader.ui;

import org.quranreader.model.*;

/** What the application needs from a downloads page, whichever design draws it. */
public interface DownloadsView {
    void recitation(Recitation value);
    void progress(Download changed);
    void refresh();
    void focusSearch();
}
