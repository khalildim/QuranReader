package org.quranreader.ui;

import javafx.geometry.Insets;
import javafx.scene.layout.VBox;

/** Reading and Windows choices on one page; updates, storage, suggestions and sources on the other. */
public final class SettingsPage extends Spread {
    public SettingsPage(I18n i18n,VBox reading,VBox about) {
        super(i18n.text("settings"),i18n.text("settingsAbout"),.5);setId("settings-pane");
        reading.getChildren().addFirst(heading(i18n.text("settings")));
        for(var content:new VBox[]{reading,about}){LayoutSupport.prepareForm(content);content.setPadding(new Insets(4,14,20,2));}
        first.getChildren().add(scroll(reading));second.getChildren().add(scroll(about));
    }
}
