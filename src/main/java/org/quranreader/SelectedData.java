package org.quranreader;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.util.Duration;

import java.util.Objects;
import java.util.concurrent.TimeUnit;

public class SelectedData {

    private final BorderPane root;
    private final Text surah;
    private final Text reader;

    public SelectedData(SurahPlayer player) {

        root = new BorderPane();

        VBox vbox = new VBox(10);
        vbox.setAlignment(Pos.CENTER);
        vbox.setPadding(new Insets(20));

        HBox hbox = new HBox(10);
        hbox.setAlignment(Pos.CENTER);
        hbox.setPadding(new Insets(20));

        surah = new Text();
        surah.setFont(new Font(20));

        reader = new Text();
        reader.setFont(new Font(20));

        Button play = new Button("Play");
        Button pause = new Button("Pause");
        Button previous = new Button("Previous Aya");
        Button next = new Button("Next Aya");

        previous.setOnAction(e -> {
            if (player != null) {
                player.previousAyah();
            }
        });

        next.setOnAction(e -> {
            if (player != null) {
                player.nextAyah();
            }
        });
        System.out.println(Boolean.parseBoolean(surah.getText()));
        play.setOnAction(e -> {
            if(!Objects.equals(surah.getText(), "") & !Objects.equals(reader.getText(), "")){
                if (player.currentPlayer == null) {
                    player.readSurah();
                } else {
                    player.currentPlayer.play();
                }
            }else {
                surah.setFill(Color.RED);
                surah.setText("Please select the reader and Surah");
                new Timeline(new KeyFrame(Duration.millis(5000),_ -> {
                    surah.setText("");
                    surah.setFill(Color.BLACK);
                })).play();

            }
        });

        pause.setOnAction(e -> {
            if (player.currentPlayer != null) {
                player.currentPlayer.pause();
            }
        });

        vbox.getChildren().addAll(reader, surah);
        hbox.getChildren().addAll(previous, play, pause, next);


        VBox all = new VBox(20, vbox, hbox);
        all.setAlignment(Pos.CENTER);

        root.setCenter(all);
    }

    public BorderPane getView() {
        return root;
    }

    public void setSurahName(String name) {
        surah.setText(name);
    }

    public void setReaderName(String name) {
        reader.setText(name);
    }
    public void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Error");
        alert.setHeaderText("An error occurred");
        alert.setContentText(message);
        alert.showAndWait();
    }
}
