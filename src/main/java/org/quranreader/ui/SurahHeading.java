package org.quranreader.ui;

import javafx.geometry.NodeOrientation;
import javafx.scene.control.*;
import javafx.scene.text.Font;
import org.quranreader.data.QuranText;

/** Decorative names are separate from Quran text and keep a plain accessible label. */
final class SurahHeading {
    private static Font font;
    private static boolean attempted;
    private SurahHeading(){}

    static int codePoint(int surah) {
        if(surah<1||surah>114)throw new IllegalArgumentException("Invalid surah: "+surah);
        // The font's surah102 ligature maps to E102, not the otherwise consecutive E066.
        return surah==102?0xE102:0xE000+surah;
    }
    private static Font font() {
        if(!attempted) {
            attempted=true;
            try(var in=SurahHeading.class.getResourceAsStream("/fonts/surah-name-v2.ttf")) {
                if(in!=null)font=Font.loadFont(in,48);
            }catch(java.io.IOException ignored){/* A normal heading remains readable. */}
        }
        return font;
    }
    static void show(Label label,QuranText.Surah surah,I18n i18n) {
        String title=i18n.text("surahTitle",surah.name(i18n.arabic()));
        label.setText(title);label.setAccessibleText(title);label.setTooltip(new Tooltip(title));
        if(i18n.arabic()&&font()!=null) {
            var glyph=new Label(Character.toString(codePoint(surah.number())));
            glyph.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
            glyph.setStyle("-fx-font-family: 'surah-name-v2'; -fx-font-size: 48px; -fx-font-weight: normal;");
            glyph.textFillProperty().bind(label.textFillProperty());
            glyph.setAccessibleText(title);glyph.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            label.setGraphic(glyph);label.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        }else {label.setGraphic(null);label.setContentDisplay(ContentDisplay.TEXT_ONLY);}
    }
}
