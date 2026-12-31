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
    private static JScrollPane scroll(Container parent){for(var c:parent.getComponents()){if(c instanceof JScrollPane p)return p;if(c instanceof Container child){var found=scroll(child);if(found!=null)return found;}}return null;}
    @Test void scrollbarStaysStableAndLongTextRemainsReachable() throws Exception {
        var quran=new org.quranreader.data.QuranText();
        String shortDua=quran.surah(3).verses().get(8).text(); // The reported reminder: Quran 3:9.
        String longDua=(shortDua+" ").repeat(8);
        var failure=new AtomicReference<Throwable>();var popup=new DesktopDuaPopup(failure::set,()->null);
        try {
            for(boolean arabic:new boolean[]{true,false})for(boolean dark:new boolean[]{true,false})for(boolean longText:new boolean[]{false,true}) {
                String value=longText?longDua:shortDua;
                popup.show(new DuaPopup.Content("Dua",value,longText?"Layout test":"Quran 3:9","Hover to pause",dark,arabic,20));
                var finished=new CountDownLatch(1);
                SwingUtilities.invokeAndWait(()->{
                    var window=window();var pane=scroll(window);var bounds=window.getBounds();
                    assertEquals(value,area(window).getText());
                    assertEquals(longText,pane.getVerticalScrollBar().isVisible());
                    var samples=new java.util.concurrent.atomic.AtomicInteger();
                    var timer=new Timer(25,null);
                    timer.addActionListener(event->{
                        try {
                            window.validate();
                            assertEquals(bounds,window.getBounds(),"Reminder bounds must remain stable across layout cycles");
                            assertEquals(longText,pane.getVerticalScrollBar().isVisible(),"Scrollbar must not blink");
                            if(!longText)assertTrue(area(window).getPreferredSize().height<=pane.getViewport().getExtentSize().height,"Short dua must fit completely without scrolling");
                            if(samples.incrementAndGet()==12){
                                if(longText){
                                    pane.getVerticalScrollBar().setValue(pane.getVerticalScrollBar().getMaximum());window.validate();
                                    assertTrue(pane.getViewport().getViewPosition().y>0,"Long dua must still scroll");
                                    assertTrue(pane.getViewport().getViewRect().getMaxY()>=pane.getViewport().getViewSize().height-1,"Last line must be reachable");
                                }
                                timer.stop();finished.countDown();
                            }
                        }catch(Throwable error){failure.set(error);timer.stop();finished.countDown();}
                    });timer.start();
                });
                assertTrue(finished.await(5,TimeUnit.SECONDS));assertNull(failure.get());
            }
        } finally {popup.close();SwingUtilities.invokeAndWait(()->{});}
    }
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
    private static final DuaPopup.Hints HINTS=new DuaPopup.Hints("Stays","Closes in {0} s");
    private static <T extends Component> T named(Container parent,String name,Class<T> type) {
        for(var c:parent.getComponents()) {
            if(name.equals(c.getName()))return type.cast(c);
            if(c instanceof Container child){var found=named(child,name,type);if(found!=null)return found;}
        }
        return null;
    }
    @Test void mushafPopupPausesAndResumesRemainingTimeAcrossRepeatedHover() throws Exception {
        var pointer=new AtomicReference<Point>();var failure=new AtomicReference<Throwable>();
        var popup=new DesktopDuaPopup(failure::set,pointer::get);var dismissed=new CountDownLatch(1);
        try {
            popup.show(new DuaPopup.Content("Dua","رَبَّنَا لَا تُزِغْ قُلُوبَنَا","Quran 3:8","",false,true,3,HINTS));
            var inside=new AtomicReference<Point>();
            SwingUtilities.invokeAndWait(()->{
                var window=window();assertFalse(window.getFocusableWindowState());assertTrue(window.isAlwaysOnTop());
                assertEquals("رَبَّنَا لَا تُزِغْ قُلُوبَنَا",named(window,"dua-reminder-text",JTextPane.class).getText());
                assertEquals("Closes in 3 s",named(window,"dua-reminder-hint",JLabel.class).getText());
                var bounds=window.getBounds();inside.set(new Point(bounds.x+20,bounds.y+20));pointer.set(inside.get());
                window.addWindowListener(new WindowAdapter(){public void windowClosed(WindowEvent e){dismissed.countDown();}});
            });
            assertFalse(dismissed.await(3600,TimeUnit.MILLISECONDS),"Hover must keep the popup open beyond its time");
            SwingUtilities.invokeAndWait(()->assertEquals("Stays",named(window(),"dua-reminder-hint",JLabel.class).getText()));
            pointer.set(null);assertFalse(dismissed.await(700,TimeUnit.MILLISECONDS),"Leaving resumes the remaining countdown");
            pointer.set(inside.get());assertFalse(dismissed.await(1500,TimeUnit.MILLISECONDS),"Coming back keeps it open");
            pointer.set(null);
            assertFalse(dismissed.await(1200,TimeUnit.MILLISECONDS),"Leaving again must not reduce the remaining time to one second");
            assertTrue(dismissed.await(2500,TimeUnit.MILLISECONDS),"Only the remaining display time is consumed");
            assertNull(failure.get());
        } finally {popup.close();SwingUtilities.invokeAndWait(()->{});}
    }
    @Test void queuedDisplaysAreBusyAndTransparentCornersDoNotHoldThem() throws Exception {
        var pointer=new AtomicReference<Point>();var failure=new AtomicReference<Throwable>();
        var popup=new DesktopDuaPopup(failure::set,pointer::get);
        try {
            SwingUtilities.invokeAndWait(()->{
                popup.show(new DuaPopup.Content("Dua","Test","Personal","",false,false,10,HINTS));
                assertTrue(popup.isShowing(),"A queued display must already block the next scheduled reminder");
            });
            SwingUtilities.invokeAndWait(()->{
                var b=window().getBounds();pointer.set(new Point(b.x,b.y));assertFalse(popup.isHovered());
                pointer.set(new Point(b.x+b.width/2,b.y+b.height/2));assertTrue(popup.isHovered());
                pointer.set(new Point(b.x+1,b.y+b.height/2));assertTrue(popup.isHovered(),"Visible edges still hold the reminder");
                assertTrue(popup.isShowing());
            });
            assertNull(failure.get());
        } finally {popup.close();SwingUtilities.invokeAndWait(()->{});}
        assertFalse(popup.isShowing());
    }
    @Test void mushafPopupClosesOnClickAndLongTextStaysReachable() throws Exception {
        var failure=new AtomicReference<Throwable>();var popup=new DesktopDuaPopup(failure::set,()->null);
        String ayah=new org.quranreader.data.QuranText().surah(3).verses().get(8).text();
        try {
            for(boolean longText:new boolean[]{false,true}) {
                String value=longText?(ayah+" ").repeat(8):ayah;
                popup.show(new DuaPopup.Content("Dua",value,"Quran 3:9","",longText,longText,20,HINTS));
                SwingUtilities.invokeAndWait(()->{});var bounds=new AtomicReference<Rectangle>();
                for(int i=0;i<8;i++) {
                    Thread.sleep(60);
                    SwingUtilities.invokeAndWait(()->{
                        var window=window();window.validate();bounds.compareAndSet(null,window.getBounds());
                        var scroll=named(window,"dua-reminder-scroll",JScrollPane.class);var text=named(window,"dua-reminder-text",JTextPane.class);
                        assertEquals(bounds.get(),window.getBounds());assertEquals(longText,scroll.getVerticalScrollBar().isVisible());
                        assertEquals(value,text.getText());
                        if(!longText)assertTrue(text.getPreferredSize().height<=scroll.getViewport().getExtentSize().height,"Short text must fit");
                        else {
                            scroll.getVerticalScrollBar().setValue(scroll.getVerticalScrollBar().getMaximum());window.validate();
                            assertTrue(scroll.getViewport().getViewRect().getMaxY()>=text.getPreferredSize().height-1,"Last line must be reachable");
                        }
                    });
                }
                SwingUtilities.invokeAndWait(()->{
                    var window=window();var text=named(window,"dua-reminder-text",JTextPane.class);
                    text.dispatchEvent(new MouseEvent(text,MouseEvent.MOUSE_CLICKED,System.currentTimeMillis(),0,1,1,1,false));assertFalse(window.isShowing());
                });
            }
            assertNull(failure.get());
        } finally {popup.close();SwingUtilities.invokeAndWait(()->{});}
    }
    @Test void mushafPopupHasRoundedCorners() throws Exception {
        SwingUtilities.invokeAndWait(()->{
            var panel=new MushafPopupPanel(new DuaPopup.Content("Dua","رَبَّنَا","Quran 3:8","",true,true,5,HINTS),440,800,()->{});
            panel.setSize(440,panel.getPreferredSize().height);panel.doLayout();
            var image=new java.awt.image.BufferedImage(panel.getWidth(),panel.getHeight(),java.awt.image.BufferedImage.TYPE_INT_ARGB);
            var graphics=image.createGraphics();panel.paint(graphics);graphics.dispose();int right=image.getWidth()-1,bottom=image.getHeight()-1;
            for(int[] corner:new int[][]{{0,0},{right,0},{0,bottom},{right,bottom}})assertEquals(0,image.getRGB(corner[0],corner[1])>>>24,"Corners must be see-through");
            assertEquals(0xffffcb5e,image.getRGB(right/2,0),"The gold line reaches the edge");
        });
    }
}
