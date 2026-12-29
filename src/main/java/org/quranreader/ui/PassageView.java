package org.quranreader.ui;

import javafx.geometry.*;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.scene.text.TextAlignment;

/** Arabic text with a caption, shared by the bookmark and dua lists. */
public final class PassageView extends VBox {
    private final Label text=new Label(),caption=new Label();
    public PassageView(boolean captionFirst) {
        super(4);setFillWidth(true);
        text.setWrapText(true);text.setMinWidth(0);text.setMaxWidth(Double.MAX_VALUE);
        // Unmirrored geometry keeps Arabic on the right in both interface languages.
        text.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
        text.setAlignment(Pos.TOP_RIGHT);text.setTextAlignment(TextAlignment.RIGHT);
        caption.setWrapText(true);caption.setMinWidth(0);caption.getStyleClass().add("muted");
        if(captionFirst)getChildren().addAll(caption,text);else getChildren().addAll(text,caption);
    }
    public void show(String passage,String description,boolean quran) {
        text.setText(passage);caption.setText(description);
        text.getStyleClass().removeAll("quran-passage","arabic-passage");
        text.getStyleClass().add(quran?"quran-passage":"arabic-passage");
    }
}
