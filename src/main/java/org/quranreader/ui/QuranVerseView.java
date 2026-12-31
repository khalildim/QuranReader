package org.quranreader.ui;

import javafx.geometry.*;
import javafx.scene.control.*;
import javafx.scene.layout.Region;
import javafx.scene.text.*;

/** Measures the complete Quran text at the actual cell width; never uses label ellipsis. */
public final class QuranVerseView extends Region {
    private static final double PADDING = 10, NUMBER_WIDTH = 40, GAP = 18, ACTION = 30;
    private final Text text = new Text();
    private final Label number = new Label();
    private Button play, tafsir, bookmark;

    public QuranVerseView() {
        setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
        // Arabic runs retain their Unicode direction. Keep geometry LTR so JavaFX
        // does not mirror RIGHT alignment into left alignment for short lines.
        text.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
        text.setTextAlignment(TextAlignment.RIGHT);
        text.setTextOrigin(VPos.TOP);
        text.getStyleClass().add("quran-text");
        number.getStyleClass().add("ayah-number");
        number.setAlignment(Pos.CENTER);
        getChildren().addAll(text, number);
        setMinWidth(0);
    }

    /** Space is always reserved for the actions, so revealing them never moves the text. */
    public void actions(Button play, Button tafsir, Button bookmark) {
        this.play = play; this.tafsir = tafsir; this.bookmark = bookmark;
        for (var button : new Button[]{play, tafsir, bookmark}) {
            button.getStyleClass().add("ayah-action");
            button.setFocusTraversable(false);
            // A quick double click on an action must not also count as a double click on the ayah.
            button.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_CLICKED, e -> e.consume());
            getChildren().add(button);
        }
    }

    public void verse(int ayah, String content, double fontSize) {
        verse(ayah,content,fontSize,QuranFont.DEFAULT);
    }
    public void verse(int ayah,String content,double fontSize,QuranFont font) {
        number.setText(Integer.toString(ayah));
        text.setText(content);
        text.setFont(font.font(fontSize));
        requestLayout();
    }

    @Override public Orientation getContentBias() { return Orientation.HORIZONTAL; }
    @Override protected double computePrefWidth(double height) { return 600; }
    @Override protected double computeMinWidth(double height) { return 120; }

    private double actionsWidth() { return play == null ? 0 : ACTION + PADDING; }

    private double textHeight(double width) {
        text.setWrappingWidth(Math.max(1, width - 2 * PADDING - NUMBER_WIDTH - GAP - actionsWidth()));
        return Math.ceil(text.getLayoutBounds().getHeight());
    }

    @Override protected double computePrefHeight(double width) {
        double side = number.prefHeight(NUMBER_WIDTH);
        if (play != null) side = Math.max(side + 2 + ACTION, 2 * ACTION);
        return 2 * PADDING + Math.max(side, textHeight(width > 0 ? width : 600));
    }

    @Override protected void layoutChildren() {
        textHeight(getWidth());
        text.relocate(PADDING + actionsWidth(), PADDING);
        double x = getWidth() - PADDING - NUMBER_WIDTH, height = number.prefHeight(NUMBER_WIDTH);
        number.resizeRelocate(x, PADDING, NUMBER_WIDTH, height);
        if (play == null) return;
        play.resizeRelocate(PADDING, PADDING, ACTION, ACTION);
        tafsir.resizeRelocate(PADDING, PADDING + ACTION, ACTION, ACTION);
        bookmark.resizeRelocate(x + (NUMBER_WIDTH - ACTION) / 2, PADDING + height + 2, ACTION, ACTION);
    }

    // Useful to verify that the entire shaped text fits, including tall Arabic diacritics.
    public double renderedTextHeight() { return text.getLayoutBounds().getHeight(); }
}
