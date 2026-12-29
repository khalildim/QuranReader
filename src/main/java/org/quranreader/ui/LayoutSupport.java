package org.quranreader.ui;

import javafx.geometry.Insets;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** Shared sizing rules for forms whose wrapped content must remain reachable. */
public final class LayoutSupport {
    private LayoutSupport() {}

    public static void shown(Node node,boolean value) {
        node.setVisible(value);node.setManaged(value);
    }

    public static ScrollPane scrollForm(VBox content) {
        prepareForm(content);
        var scroll=new ScrollPane(content);
        scroll.setFitToWidth(true);scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setMinSize(0,0);
        return scroll;
    }

    public static void prepareForm(VBox content) {
        content.setMinWidth(0);content.setMinHeight(Region.USE_PREF_SIZE);
        for(Node child:content.getChildren()) {
            if(child instanceof Region region)region.setMinHeight(Region.USE_PREF_SIZE);
            if(child instanceof Labeled label){label.setWrapText(true);label.setMinWidth(0);}
            if(child instanceof VBox nested)prepareForm(nested);
        }
    }

    public static VBox field(String title,Node control) {
        var label=new Label(title);label.setWrapText(true);label.setLabelFor(control);
        var box=new VBox(4,label,control);box.setMinHeight(Region.USE_PREF_SIZE);
        return box;
    }

    /** Applies the current colours, stylesheet and reading direction to a secondary window. */
    public static void theme(Dialog<?> dialog,Scene owner) {
        dialog.initOwner(owner.getWindow());
        var pane=dialog.getDialogPane();
        pane.getStylesheets().setAll(owner.getStylesheets());
        if(owner.getRoot().getStyleClass().contains("dark"))pane.getStyleClass().add("dark");
        pane.setNodeOrientation(owner.getRoot().getNodeOrientation());
    }

    /** The caller detaches and restores content so existing control state is preserved. */
    public static void dialog(Node owner,I18n i18n,String title,VBox content,double height) {
        var scroll=scrollForm(content);scroll.setPadding(new Insets(12));
        try {window(owner.getScene(),i18n,title,scroll,720,height).showAndWait();} finally {scroll.setContent(null);}
    }

    public static Dialog<Void> window(Scene owner,I18n i18n,String title,Node content,double width,double height) {
        var dialog=new Dialog<Void>();theme(dialog,owner);dialog.setTitle(title);dialog.setResizable(true);
        var pane=dialog.getDialogPane();pane.setContent(content);
        pane.setPrefSize(Math.min(width,owner.getWidth()-40),Math.min(height,owner.getHeight()-60));
        pane.getButtonTypes().add(new ButtonType(i18n.text("close"),ButtonBar.ButtonData.CANCEL_CLOSE));
        return dialog;
    }
}
