package org.quranreader;

import javafx.scene.control.Alert;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;


import java.io.File;

public class SurahPlayer {

    private String basePath;     // example: "C:/quran/alafasy/"
    private String pattern;      // "%06d.mp3"
    public int currentIndex;
    private int surahNumber;
    public MediaPlayer currentPlayer;
    private MediaPlayer nextPlayer;
    private  SurahField surah;
    private SelectedData selectedData;

    public interface SurahChangeListener {
        void onSurahChanged(int newSurah);
    }

    private SurahChangeListener listener;

    public void setSurahChangeListener(SurahChangeListener listener) {
        this.listener = listener;
    }

    public void readSurah() {
        try {


            String filename = String.format(pattern, currentIndex);
            File file = new File(basePath + filename);

            System.out.println("Loading: " + file.getAbsolutePath());

            if (!file.exists()) {
                System.out.println("❌ Missing file → skip");
                changeSurah();
                return;
            }

            Media media = new Media(file.toURI().toString());
            currentPlayer = new MediaPlayer(media);

            preloadNext();

            currentPlayer.setOnReady(() -> currentPlayer.play());

            currentPlayer.setOnEndOfMedia(() -> {
                MediaPlayer tmp = nextPlayer;
                currentIndex++;


                if (tmp != null) {
                    tmp.setOnReady(tmp::play);
                    currentPlayer = tmp;
                }
                readSurah();
            });


            currentPlayer.setOnError(() -> {
                System.out.println("❌ Error in file → skip");
                currentIndex++;
                readSurah();
            });
        }catch (Exception _){
            showError("something went wrong the Surah Reader will start again ...");
            readSurah();
        }
    }
    public void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Error");
        alert.setHeaderText("An error occurred");
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void preloadNext() {

        String filename = String.format(pattern, currentIndex + 1);
        File next = new File(basePath + filename);

        System.out.println("Preloading: " + next.getAbsolutePath());

        if (!next.exists()) {
            nextPlayer = null;
            return;
        }

        Media media = new Media(next.toURI().toString());
        nextPlayer = new MediaPlayer(media);
    }

    public void getReaderData(String name, String path, String pattern) {
        // path MUST be absolute now, like:
        // "C:/quran/alafasy/"
        if (!path.endsWith("/")) path = path + "/";
        this.basePath = path;
        this.pattern = pattern;
    }

    public void getSurahData(int number) {
        this.currentIndex = number * 1000;
        System.out.println(currentIndex);
        System.out.println(number);
        surahNumber = number;
    }
    public void changeSurah(){
        surahNumber++;
        currentIndex = surahNumber * 1000;
        if (listener != null) listener.onSurahChanged(surahNumber);
        readSurah();
    }

    public void nextAyah() {
        currentIndex++;

        // Stop current player safely
        if (currentPlayer != null) {
            currentPlayer.stop();
            currentPlayer.dispose();
        }

        readSurah();
    }

    public void previousAyah() {

        // Stop if at first ayah of surah
        int firstAyah = surahNumber * 1000;
        if (currentIndex <= firstAyah) {
            System.out.println("❌ Already at first ayah");
            return;
        }

        currentIndex--;

        if (currentPlayer != null) {
            currentPlayer.dispose();
            readSurah();
        }
    }
}
