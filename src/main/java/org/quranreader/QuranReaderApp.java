package org.quranreader;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import models.Surah;


public class QuranReaderApp extends Application {

    @Override
    public void start(Stage stage) {

        BorderPane root = new BorderPane();
        Scene scene = new Scene(root, 800, 600);

        stage.setTitle("Quran Reader");
        stage.getIcons().add(new Image(getClass().getResourceAsStream("/images/quran.png")));

        ReciterField reciterField = new ReciterField();
        SurahField surahField = new SurahField();

        SurahPlayer player = new SurahPlayer();
        SelectedData ui = new SelectedData(player);

        // Surah selection
        surahField.getListView().getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                ui.setSurahName(newVal.getName());
                player.getSurahData(newVal.getNumber());
            }
        });

        // Reciter selection
        reciterField.getListView().getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                ui.setReaderName(newVal.getName());
                player.getReaderData(newVal.getName(), newVal.getPath(), newVal.getPattern());
            }
        });

        // Update UI when surah auto-changes
        player.setSurahChangeListener(newSurah -> {
            Surah s = surahField.getListView().getItems().stream()
                    .filter(x -> x.getNumber() == newSurah)
                    .findFirst()
                    .orElse(null);

            if (s != null) {
                ui.setSurahName(s.getName());
                surahField.getListView().getSelectionModel().select(s);
                surahField.getListView().scrollTo(s);
            }
        });

        VBox left = new VBox(reciterField.getListView(), surahField.getListView());
        root.setLeft(left);
        root.setCenter(ui.getView());

        stage.setScene(scene);
        stage.show();
    }

    public static void main(String[] args) {
        launch();
    }
}
