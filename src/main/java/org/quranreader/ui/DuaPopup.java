package org.quranreader.ui;

public interface DuaPopup extends AutoCloseable {
    record Content(String title,String text,String source,String dismiss,boolean dark,boolean arabic,int seconds) {}
    void show(Content content);
    default boolean isHovered(){return false;}
    void hide();
    @Override void close();
}
