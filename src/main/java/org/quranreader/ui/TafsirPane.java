package org.quranreader.ui;

import java.util.function.*;
import javafx.geometry.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.TextAlignment;
import org.quranreader.data.*;

/** Offline, separately labelled commentary for a selected ayah. No audio side effects. */
public final class TafsirPane extends BorderPane {
    private final I18n i18n;
    private final TafsirText tafsir;
    private final QuranText.Surah surah;
    private final IntConsumer selection;
    private final Label reference=new Label(),verse=arabicLabel(),text=arabicLabel(),footnotes=arabicLabel();
    private final Button previous=new Button(),next=new Button();
    private final ScrollPane scroll;
    private int ayah;

    public TafsirPane(I18n i18n,TafsirText tafsir,QuranText.Surah surah,int ayah,
                      double fontSize,IntConsumer selection,Consumer<String> openLink) {
        this.i18n=i18n;this.tafsir=tafsir;this.surah=surah;this.selection=selection;
        setNodeOrientation(i18n.arabic()?NodeOrientation.RIGHT_TO_LEFT:NodeOrientation.LEFT_TO_RIGHT);
        getStyleClass().add("tafsir-pane");setPadding(new Insets(16));
        reference.getStyleClass().add("section-title");reference.setWrapText(true);reference.setId("tafsir-reference");
        var heading=new Label(i18n.text("tafsirTitle"));heading.getStyleClass().add("surah-heading");heading.setWrapText(true);
        var attribution=new Label(i18n.text("tafsirAttribution",TafsirText.VERSION));
        attribution.setWrapText(true);attribution.getStyleClass().add("muted");
        var header=new VBox(8,heading,attribution,reference);header.setPadding(new Insets(0,0,14,0));setTop(header);

        verse.getStyleClass().add("tafsir-verse");verse.setId("tafsir-verse");
        fontFace(QuranFont.DEFAULT,fontSize);
        text.setId("tafsir-text");text.setStyle("-fx-font-size: "+Math.clamp(fontSize*.75,20,32)+"px;");
        footnotes.setId("tafsir-footnotes");footnotes.setStyle("-fx-font-size: 19px;");
        var explanation=new Label(i18n.text("tafsirExplanation"));explanation.getStyleClass().add("section-title");
        var notesHeading=new Label(i18n.text("tafsirFootnotes"));notesHeading.getStyleClass().add("section-title");
        notesHeading.visibleProperty().bind(footnotes.visibleProperty());notesHeading.managedProperty().bind(notesHeading.visibleProperty());
        var verseSection=new TitledPane(i18n.text("tafsirVerse"),verse);
        verseSection.setId("tafsir-verse-section");verseSection.setAnimated(false);verseSection.setExpanded(false);
        var content=new VBox(16,verseSection,explanation,text,notesHeading,footnotes);
        content.setPadding(new Insets(10,18,18,10));content.setMinWidth(0);
        scroll=new ScrollPane(content);scroll.setId("tafsir-scroll");scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);scroll.setMinHeight(120);setCenter(scroll);

        previous.setText(i18n.text("previousAyah"));previous.setId("tafsir-previous");previous.setOnAction(e -> navigate(this.ayah-1));
        next.setText(i18n.text("nextAyah"));next.setId("tafsir-next");next.setOnAction(e -> navigate(this.ayah+1));
        Hyperlink source=new Hyperlink(i18n.text("tafsirSource"));source.setWrapText(true);
        source.setOnAction(e -> openLink.accept(TafsirText.sourceUrl(surah.number(),this.ayah)));
        Hyperlink terms=new Hyperlink(i18n.text("tafsirTerms"));terms.setWrapText(true);
        terms.setOnAction(e -> openLink.accept(TafsirText.TERMS));
        var navigation=new FlowPane(10,8,previous,next,source,terms);
        navigation.setPadding(new Insets(14,0,0,0));setBottom(navigation);
        show(ayah);
    }
    private static Label arabicLabel() {
        var label=new Label();label.setWrapText(true);label.setMinWidth(0);label.setMaxWidth(Double.MAX_VALUE);
        // Keep geometry unmirrored; Unicode bidi still lays out Arabic right-to-left.
        label.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
        label.setAlignment(Pos.TOP_RIGHT);label.setTextAlignment(TextAlignment.RIGHT);
        return label;
    }
    public void fontFace(QuranFont font,double size){verse.setStyle(font.css()+"-fx-font-size: "+size+"px;");verse.setFont(font.font(size));}
    private void navigate(int value) {show(value);selection.accept(value);}
    private void show(int value) {
        var entry=tafsir.entry(surah.number(),value);ayah=value;
        reference.setText(surah.name(i18n.arabic())+" · "+i18n.text("ayah",value));
        verse.setText(surah.verses().get(value-1).text());text.setText(entry.text());footnotes.setText(entry.footnotes());
        footnotes.setVisible(!entry.footnotes().isBlank());footnotes.setManaged(footnotes.isVisible());
        previous.setDisable(value==1);next.setDisable(value==surah.verses().size());scroll.setVvalue(0);
    }
}
