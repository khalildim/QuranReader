package org.quranreader.ui;

import javafx.geometry.*;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.text.*;

/** Measures the complete Quran text at the actual cell width; never uses label ellipsis. */
public final class QuranVerseView extends Region {
    private static final double PADDING = 10, NUMBER_WIDTH = 40, GAP = 18;
    private final Text text = new Text();
    private final Label number = new Label();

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

    public void verse(int ayah, String content, double fontSize) {
        number.setText(Integer.toString(ayah));
        text.setText(content);
        text.setFont(Font.font("Amiri Quran", fontSize));
        requestLayout();
    }

    @Override public Orientation getContentBias() { return Orientation.HORIZONTAL; }
    @Override protected double computePrefWidth(double height) { return 600; }
    @Override protected double computeMinWidth(double height) { return 120; }

    private double textHeight(double width) {
        text.setWrappingWidth(Math.max(1, width - 2 * PADDING - NUMBER_WIDTH - GAP));
        return Math.ceil(text.getLayoutBounds().getHeight());
    }

    @Override protected double computePrefHeight(double width) {
        return 2 * PADDING + Math.max(number.prefHeight(NUMBER_WIDTH), textHeight(width > 0 ? width : 600));
    }

    @Override protected void layoutChildren() {
        textHeight(getWidth());
        text.relocate(PADDING, PADDING);
        number.resizeRelocate(getWidth() - PADDING - NUMBER_WIDTH, PADDING,
                NUMBER_WIDTH, number.prefHeight(NUMBER_WIDTH));
    }

    // Useful to verify that the entire shaped text fits, including tall Arabic diacritics.
    public double renderedTextHeight() { return text.getLayoutBounds().getHeight(); }
}
