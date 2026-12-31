package org.quranreader.ui;

import java.util.Map;
import javafx.geometry.NodeOrientation;
import javafx.scene.control.*;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.*;

/** Small original vector icons, coloured by the stylesheet in both themes. */
public final class Icons {
    private static final Map<String,String> PATHS=Map.ofEntries(
            Map.entry("play","M8 5 L19 12 L8 19 Z"),
            Map.entry("pause","M7 5 H10 V19 H7 Z M14 5 H17 V19 H14 Z"),
            Map.entry("theme","M12 3 A9 9 0 1 0 12 21 A9 9 0 1 0 12 3 Z M12 5 A7 7 0 0 0 12 19 Z"),
            Map.entry("previousAyah","M15 5 L17 7 L12 12 L17 17 L15 19 L8 12 Z"),
            Map.entry("nextAyah","M9 5 L7 7 L12 12 L7 17 L9 19 L16 12 Z"),
            Map.entry("previous","M5 5 H7.5 V19 H5 Z M19 5 L9 12 L19 19 Z"),
            Map.entry("next","M16.5 5 H19 V19 H16.5 Z M5 5 L15 12 L5 19 Z"),
            Map.entry("bookmark","M7 4 H17 V20 L12 16 L7 20 Z M8.8 5.8 V16.4 L12 13.8 L15.2 16.4 V5.8 Z"),
            Map.entry("bookmarks","M7 4 H17 V20 L12 16 L7 20 Z"),
            Map.entry("bookmarked","M7 4 H17 V20 L12 16 L7 20 Z"),
            Map.entry("read","M4 5 H10.4 L11.2 6 V19 L10.2 18 H4 Z M20 5 H13.6 L12.8 6 V19 L13.8 18 H20 Z"),
            Map.entry("library","M10.8 4 H13.2 V11 H17 L12 16 L7 11 H10.8 Z M5 18 H19 V20 H5 Z"),
            Map.entry("history","M12 3 A9 9 0 1 0 12 21 A9 9 0 1 0 12 3 Z M12 5 A7 7 0 1 1 12 19 A7 7 0 1 1 12 5 Z M11 7 H13 V11.5 L16 13.8 L14.8 15.4 L11 12.6 Z"),
            Map.entry("settings","M4 6 H13 V8 H4 Z M14 4.5 H16 V9.5 H14 Z M17 6 H20 V8 H17 Z M4 15 H7 V17 H4 Z M8 13.5 H10 V18.5 H8 Z M11 15 H20 V17 H11 Z"),
            Map.entry("duas","M12 3 C8 3 6.5 6 6.5 9 V14 L4.5 17 H19.5 L17.5 14 V9 C17.5 6 16 3 12 3 Z M10 18.5 H14 A2 2 0 0 1 10 18.5 Z"));
    private Icons() {}

    public static StackPane of(String name) {
        var shape=new SVGPath();shape.setFillRule(FillRule.EVEN_ODD);shape.getStyleClass().add("icon-shape");
        var icon=new StackPane(shape);icon.getStyleClass().add("icon");
        icon.setMinSize(20,20);icon.setPrefSize(20,20);icon.setMaxSize(20,20);
        // Media and clock symbols keep one direction in both languages.
        icon.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
        set(icon,name);return icon;
    }
    public static void set(StackPane icon,String name) {
        ((SVGPath)icon.getChildren().getFirst()).setContent(PATHS.getOrDefault(name,""));
    }
    public static Button button(String icon,String label,Runnable action) {
        var button=new Button(null,of(icon));button.getStyleClass().add("icon-button");
        label(button,label);button.setOnAction(e->action.run());return button;
    }
    /** An icon-only control always carries its name for both pointer and screen-reader users. */
    public static void label(ButtonBase button,String label) {
        if(label.equals(button.getAccessibleText()))return;
        button.setAccessibleText(label);button.setTooltip(new Tooltip(label));
    }
}
