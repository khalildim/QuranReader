package org.quranreader.ui;

import java.awt.*;
import java.awt.event.*;
import java.util.List;
import java.util.function.*;
import javafx.application.Platform;
import javafx.geometry.NodeOrientation;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.Region;
import javafx.scene.robot.Robot;
import javafx.stage.*;
import javax.imageio.ImageIO;
import javax.swing.Timer;

/**
 * The icon in the Windows notification area. AWT owns the icon; the quick menu is JavaFX so that
 * it follows the application's language, direction and theme.
 */
public final class TrayController implements AutoCloseable {
    private static final int ATTEMPTS=15;
    private final Runnable open;
    private final Supplier<List<MenuItem>> items;
    private final Supplier<Scene> style;
    private volatile boolean available,closed;
    private TrayIcon icon;
    private Stage owner;
    private ContextMenu menu;

    /** All callbacks run on the JavaFX thread. */
    public TrayController(Runnable open,Supplier<List<MenuItem>> items,Supplier<Scene> style) {
        this.open=open;this.items=items;this.style=style;
    }
    /** Reports false when there is no usable notification area, so the window must stay reachable. */
    public void install(String tooltip,Consumer<Boolean> result) {
        EventQueue.invokeLater(()->add(tooltip,result,1));
    }
    private void add(String tooltip,Consumer<Boolean> result,int attempt) {
        if(closed)return;
        try {
            if(!SystemTray.isSupported())throw new AWTException("No notification area");
            if(icon==null) {
                var image=ImageIO.read(TrayController.class.getResource("/images/quran.png"));
                icon=new TrayIcon(image.getScaledInstance(64,64,Image.SCALE_SMOOTH),tooltip);icon.setImageAutoSize(true);
                icon.addMouseListener(new MouseAdapter(){
                    @Override public void mouseReleased(MouseEvent e) {
                        if(e.getButton()==MouseEvent.BUTTON1)Platform.runLater(open);
                        else if(e.getButton()==MouseEvent.BUTTON3)Platform.runLater(TrayController.this::showMenu);
                    }
                });
            }
            SystemTray.getSystemTray().add(icon);available=true;
            Platform.runLater(()->result.accept(true));
        } catch(AWTException e) {
            // While signing in, Windows may start applications before its taskbar is ready.
            if(attempt<ATTEMPTS){var retry=new Timer(2000,event->add(tooltip,result,attempt+1));retry.setRepeats(false);retry.start();}
            else Platform.runLater(()->result.accept(false));
        } catch(Exception e){e.printStackTrace();Platform.runLater(()->result.accept(false));}
    }
    public boolean available(){return available&&!closed;}
    public void tooltip(String value){EventQueue.invokeLater(()->{if(icon!=null)icon.setToolTip(value);});}
    public void notify(String title,String text) {
        EventQueue.invokeLater(()->{if(available())icon.displayMessage(title,text,TrayIcon.MessageType.NONE);});
    }
    /** Public so that the menu can be opened without simulating a click on the Windows taskbar. */
    public void showMenu() {
        if(closed)return;
        hideMenu();
        var pointer=new Robot().getMousePosition();var current=style.get();
        // An invisible owner gives the menu keyboard focus and closes it when the user clicks elsewhere.
        var anchor=new Region();var scene=new Scene(anchor,1,1);
        scene.getStylesheets().setAll(current.getStylesheets());
        if(current.getRoot().getStyleClass().contains("dark"))anchor.getStyleClass().add("dark");
        boolean rtl=current.getRoot().getNodeOrientation()==NodeOrientation.RIGHT_TO_LEFT;
        scene.setNodeOrientation(rtl?NodeOrientation.RIGHT_TO_LEFT:NodeOrientation.LEFT_TO_RIGHT);
        var stage=new Stage(StageStyle.UTILITY);owner=stage;
        stage.setOpacity(0);stage.setAlwaysOnTop(true);stage.setScene(scene);
        stage.setX(pointer.getX());stage.setY(pointer.getY());stage.show();stage.toFront();stage.requestFocus();
        var popup=new ContextMenu(items.get().toArray(MenuItem[]::new));menu=popup;
        popup.setId("tray-menu");popup.setAutoHide(true);
        // The taskbar is normally at the bottom, so the menu grows upwards; it is kept on screen elsewhere.
        popup.setAnchorLocation(PopupWindow.AnchorLocation.CONTENT_BOTTOM_LEFT);
        // Windows closes a menu together with its owner, so the menu must finish closing first.
        popup.setOnHidden(e->Platform.runLater(stage::hide));
        stage.focusedProperty().addListener((o,old,focused)->{if(!focused)Platform.runLater(popup::hide);});
        popup.show(anchor,pointer.getX(),pointer.getY());
    }
    private void hideMenu(){if(menu!=null)menu.hide();if(owner!=null)owner.hide();menu=null;owner=null;}
    @Override public void close() {
        closed=true;hideMenu();
        EventQueue.invokeLater(()->{if(icon!=null)SystemTray.getSystemTray().remove(icon);icon=null;});
    }
}
