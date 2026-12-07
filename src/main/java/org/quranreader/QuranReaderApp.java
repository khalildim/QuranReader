package org.quranreader;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.*;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.SplitPane;
import javafx.scene.image.Image;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;
import models.Reciter;
import models.Surah;

public final class QuranReaderApp extends Application {
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "quran-library");
        thread.setDaemon(true);
        return thread;
    });
    private final BookmarkStore bookmarks = BookmarkStore.userStore();
    private SurahPlayer player;
    private SelectedData ui;
    private ReciterField reciters;
    private SurahField surahs;
    private Reciter selectedReciter;
    private int selectedSurah;
    private boolean syncingSelection;
    private boolean closing;
    private boolean scanning;
    private long scanGeneration;
    private Task<List<AudioTrack>> scan;
    private Timeline autosave;
    private BookmarkStore.Bookmark lastSaved;

    @Override public void start(Stage stage) {
        try {
            reciters = new ReciterField(QuranLibrary.loadReciters());
            surahs = new SurahField(QuranLibrary.loadSurahs());
        } catch (IOException e) {
            Alert alert = new Alert(Alert.AlertType.ERROR, e.getMessage());
            alert.setHeaderText("Quran Reader could not load its library");
            alert.showAndWait();
            Platform.exit();
            return;
        }
        player = new SurahPlayer();
        ui = new SelectedData(player);

        surahs.getListView().getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> {
            if (selected == null || syncingSelection || surahs.isFiltering()) return;
            saveBookmark();
            selectedSurah = selected.getNumber();
            ui.setSurahName(selected.getName());
            if (!scanning) player.selectSurah(selectedSurah);
        });
        reciters.getListView().getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> {
            if (selected != null && !syncingSelection && !reciters.isFiltering()) loadReciter(selected, null);
        });
        player.trackProperty().addListener((obs, old, track) -> {
            if (track == null) return;
            boolean changedSurah = selectedSurah != track.surah();
            selectedSurah = track.surah();
            Surah selected = surahs.getItems().get(selectedSurah - 1);
            ui.setSurahName(selected.getName());
            // Advancing within a surah must not erase a search the user is typing.
            if (!changedSurah) return;
            syncingSelection = true;
            try { surahs.select(selected); } finally { syncingSelection = false; }
        });
        player.stateProperty().addListener((obs, old, state) -> {
            if (state == SurahPlayer.State.PAUSED || state == SurahPlayer.State.FINISHED) saveBookmark();
        });

        VBox library = new VBox(20, reciters.getView(), surahs.getView());
        library.getStyleClass().add("library-panel");
        VBox.setVgrow(reciters.getView(), Priority.SOMETIMES);
        VBox.setVgrow(surahs.getView(), Priority.ALWAYS);
        reciters.getView().setPrefHeight(245);
        surahs.getView().setPrefHeight(400);
        library.setMinWidth(270);
        ui.getView().setMinWidth(390);
        SplitPane root = new SplitPane(library, ui.getView());
        root.setDividerPositions(0.35);
        Scene scene = new Scene(root, 1000, 720);
        var stylesheet = getClass().getResource("/org/quranreader/app.css");
        if (stylesheet != null) scene.getStylesheets().add(stylesheet.toExternalForm());
        var icon = getClass().getResource("/images/quran.png");
        if (icon != null) stage.getIcons().add(new Image(icon.toExternalForm()));
        stage.setTitle("Quran Reader");
        stage.setMinWidth(740);
        stage.setMinHeight(560);
        stage.setScene(scene);
        stage.show();

        try {
            bookmarks.load().ifPresent(saved -> reciters.getItems().stream()
                    .filter(reciter -> reciter.getId().equals(saved.reciterId())).findFirst().ifPresent(reciter -> {
                        syncingSelection = true;
                        try {
                            reciters.select(reciter);
                            surahs.select(surahs.getItems().get(saved.surah() - 1));
                        } finally { syncingSelection = false; }
                        selectedSurah = saved.surah();
                        ui.setSurahName(surahs.getItems().get(selectedSurah - 1).getName());
                        loadReciter(reciter, saved);
                    }));
        } catch (IOException e) { ui.showNotice("Could not restore the last position. You can still select and play audio."); }
        autosave = new Timeline(new KeyFrame(Duration.seconds(15), event -> saveBookmark()));
        autosave.setCycleCount(Timeline.INDEFINITE);
        autosave.play();
    }

    private void loadReciter(Reciter reciter, BookmarkStore.Bookmark saved) {
        saveBookmark();
        selectedReciter = reciter;
        ui.setReaderName(reciter.getName());
        if (scan != null) scan.cancel(true);
        long generation = ++scanGeneration;
        scanning = true;
        player.beginLoading();
        Task<List<AudioTrack>> task = new Task<>() {
            @Override protected List<AudioTrack> call() throws IOException { return AudioCatalog.scan(reciter); }
        };
        scan = task;
        task.setOnSucceeded(event -> {
            if (closing || generation != scanGeneration) return;
            scanning = false;
            player.setCatalog(task.getValue(), selectedSurah, saved == null ? -1 : saved.trackIndex(),
                    saved == null ? 0 : saved.seconds());
        });
        task.setOnFailed(event -> {
            if (closing || generation != scanGeneration) return;
            scanning = false;
            player.fail(task.getException().getMessage());
        });
        worker.execute(task);
    }

    private void saveBookmark() {
        if (player == null || selectedReciter == null || player.trackProperty().get() == null) return;
        var snapshot = new BookmarkStore.Bookmark(selectedReciter.getId(),
                player.trackProperty().get().index(), player.positionProperty().get());
        if (snapshot.equals(lastSaved)) return;
        lastSaved = snapshot;
        worker.execute(() -> {
            try { bookmarks.save(snapshot); }
            catch (IOException e) {
                Platform.runLater(() -> {
                    lastSaved = null;
                    if (!closing) ui.showNotice("Could not save your playback position.");
                });
            }
        });
    }

    @Override public void stop() {
        closing = true;
        if (autosave != null) autosave.stop();
        if (scan != null) scan.cancel(true);
        saveBookmark();
        if (player != null) player.close();
        worker.shutdown();
        try {
            if (!worker.awaitTermination(3, TimeUnit.SECONDS)) worker.shutdownNow();
        } catch (InterruptedException e) {
            worker.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    public static void main(String[] args) { launch(args); }
}
