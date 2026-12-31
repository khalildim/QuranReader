package org.quranreader.ui;

public interface DuaPopup extends AutoCloseable {
    /** The two messages of the mushaf design; {0} is the number of seconds left. */
    record Hints(String held,String counting) {}
    /** Without hints the popup is drawn in the classic design. */
    record Content(String title,String text,String source,String dismiss,boolean dark,boolean arabic,int seconds,Hints hints) {
        public Content(String title,String text,String source,String dismiss,boolean dark,boolean arabic,int seconds) {
            this(title,text,source,dismiss,dark,arabic,seconds,null);
        }
    }
    void show(Content content);
    default boolean isHovered(){return false;}
    /** Includes a display queued on the desktop thread. Scheduled reminders must wait. */
    default boolean isShowing(){return isHovered();}
    void hide();
    @Override void close();
}
