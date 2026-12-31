package org.quranreader.ui;

import org.quranreader.data.QuranText;
import org.quranreader.model.Download;

/** What the application needs from a reading page, whichever design draws it. */
public interface ReaderView {
    void show(QuranText.Surah surah,String reciter,int readingAyah);
    void selectAyah(int ayah);
    void focusText();
    void fontSize(double value);
    void fontFace(QuranFont value);
    void highlight();
    void refresh();
    void download(boolean available,Download current);
    void togglePlayback();
    void toggleBookmark();
    void refreshBookmarks();
}
