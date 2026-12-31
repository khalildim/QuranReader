package org.quranreader.ui;

public interface DuaPopup extends AutoCloseable {
    /** The two messages of the mushaf design; {0} is the number of seconds left. The third replaces the first once the reminder was counted. */
    record Hints(String held,String counting,String read) {
        public Hints(String held,String counting){this(held,counting,"");}
    }
    /** Without hints the popup is drawn in the classic design. */
    record Content(String title,String text,String source,String dismiss,boolean dark,boolean arabic,int seconds,Hints hints) {
        public Content(String title,String text,String source,String dismiss,boolean dark,boolean arabic,int seconds) {
            this(title,text,source,dismiss,dark,arabic,seconds,null);
        }
        Content counted(String message) {
            return new Content(title,text,source,dismiss,dark,arabic,seconds,new Hints(hints.held(),hints.counting(),message));
        }
    }
    void show(Content content);
    /** Runs the action once if the reader stops on the popup with the mouse or clicks it. */
    default void show(Content content,Runnable read){show(content);}
    default boolean isHovered(){return false;}
    /** Includes a display queued on the desktop thread. Scheduled reminders must wait. */
    default boolean isShowing(){return isHovered();}
    void hide();
    @Override void close();
}
