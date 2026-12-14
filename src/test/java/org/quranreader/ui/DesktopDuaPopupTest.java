package org.quranreader.ui;

import static org.junit.jupiter.api.Assertions.*;
import java.awt.*;
import java.awt.event.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.*;
import org.quranreader.ui.*;

@EnabledOnOs(OS.WINDOWS)
class DesktopDuaPopupTest {
    private static JWindow window(){return java.util.Arrays.stream(Window.getWindows()).filter(w->w instanceof JWindow&&w.isShowing()&&"dua-reminder".equals(w.getName())).map(w->(JWindow)w).findFirst().orElseThrow();}
    private static JTextArea area(Container parent){for(var c:parent.getComponents()){if(c instanceof JTextArea a)return a;if(c instanceof Container child){var found=area(child);if(found!=null)return found;}}return null;}
    private static JTextArea sourceArea(Container parent){for(var c:parent.getComponents()){if(c instanceof JTextArea a&&"dua-reminder-source".equals(a.getName()))return a;if(c instanceof Container child){var found=sourceArea(child);if(found!=null)return found;}}return null;}
    @Test void longSourceAndDisputedLabelWrapInsideTheReminder() throws Exception {
        var failure=new AtomicReference<Throwable>();var popup=new DesktopDuaPopup(failure::set,()->null);
        String source="Disputed authenticity · Al-Tabarani, Al-Mujam al-Awsat 4692 · chain graded good by al-Haythami; weak by al-Albani.";
        try {
            popup.show(new DuaPopup.Content("Dua","اللهم ضع في أرضنا بركتها وزينتها وسكنها.",source,"Click to dismiss",false,false,10));
            SwingUtilities.invokeAndWait(()->{
                var area=sourceArea(window());assertNotNull(area);assertEquals(source,area.getText());
                assertTrue(area.getLineWrap());assertTrue(area.getWrapStyleWord());
                assertTrue(area.getWidth()<window().getWidth());assertTrue(area.getHeight()>=area.getPreferredSize().height);
                assertTrue(area.getHeight()>area.getFontMetrics(area.getFont()).getHeight(),"Long source must occupy more than one line");
            });assertNull(failure.get());
        } finally {popup.close();SwingUtilities.invokeAndWait(()->{});}
    }
    @Test void popupIsNonFocusablePreservesTextAndDismissesOnClickOrTimeout() throws Exception {
        var failure=new AtomicReference<Throwable>();var popup=new DesktopDuaPopup(failure::set,()->null);
        var content=new DuaPopup.Content("Dua","رَبَّنَا لَا تُزِغْ قُلُوبَنَا","Quran 3:8","Click to dismiss",true,true,3);
        try {
            popup.show(content);
            SwingUtilities.invokeAndWait(()->{
                var window=window();assertFalse(window.getFocusableWindowState());assertFalse(window.isAutoRequestFocus());assertTrue(window.isAlwaysOnTop());
                var text=area(window);assertEquals(content.text(),text.getText());assertFalse(text.getComponentOrientation().isLeftToRight());
                text.dispatchEvent(new MouseEvent(text,MouseEvent.MOUSE_CLICKED,System.currentTimeMillis(),0,1,1,1,false));assertFalse(window.isShowing());
            });
            var dismissed=new CountDownLatch(1);popup.show(content);
            SwingUtilities.invokeAndWait(()->window().addWindowListener(new WindowAdapter(){public void windowClosed(WindowEvent e){dismissed.countDown();}}));
            assertTrue(dismissed.await(6,TimeUnit.SECONDS),"Configured timeout must close the popup");assertNull(failure.get());
        } finally {popup.close();SwingUtilities.invokeAndWait(()->{});}
    }
    @Test void closingBeforeQueuedDisplayPreventsLatePopup() throws Exception {
        var popup=new DesktopDuaPopup(e->fail(e));
        SwingUtilities.invokeAndWait(()->{
            popup.show(new DuaPopup.Content("Dua","test","personal","dismiss",false,false,3));popup.close();
        });
        SwingUtilities.invokeAndWait(()->assertTrue(java.util.Arrays.stream(Window.getWindows()).noneMatch(w->"dua-reminder".equals(w.getName())&&w.isShowing())));
    }
    @Test void hoveringBeyondTimeoutKeepsPopupVisibleAndLeavingResumesCountdown() throws Exception {
        var pointer=new AtomicReference<Point>();var failure=new AtomicReference<Throwable>();
        var popup=new DesktopDuaPopup(failure::set,pointer::get);var dismissed=new CountDownLatch(1);
        try {
            popup.show(new DuaPopup.Content("Dua","Read at your own pace","Personal entry","Hover to pause",false,false,3));
            SwingUtilities.invokeAndWait(()->{
                var window=window();var bounds=window.getBounds();pointer.set(new Point(bounds.x+20,bounds.y+20));
                window.addWindowListener(new WindowAdapter(){public void windowClosed(WindowEvent e){dismissed.countDown();}});
            });
            assertFalse(dismissed.await(3500,TimeUnit.MILLISECONDS),"Hover must keep the popup visible beyond its duration");
            SwingUtilities.invokeAndWait(()->{assertTrue(window().isShowing());assertTrue(popup.isHovered());});
            pointer.set(null);
            assertFalse(dismissed.await(700,TimeUnit.MILLISECONDS),"Leaving resumes remaining time instead of dismissing immediately");
            assertTrue(dismissed.await(4,TimeUnit.SECONDS));assertNull(failure.get());
        } finally {popup.close();SwingUtilities.invokeAndWait(()->{});}
    }
}
