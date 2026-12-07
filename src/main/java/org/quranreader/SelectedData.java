package org.quranreader;

import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;

public final class SelectedData {
    private final VBox root;
    private final Label surah = new Label("Choose a surah");
    private final Label reader = new Label("Choose a reciter");
    private final Label notice = new Label();
    private boolean updatingSlider;

    public SelectedData(SurahPlayer player) {
        Label heading = new Label("NOW PLAYING");
        heading.getStyleClass().add("eyebrow");
        surah.getStyleClass().add("surah-title");
        surah.setWrapText(true);
        surah.setAlignment(Pos.CENTER);
        reader.getStyleClass().add("reciter-title");
        reader.setWrapText(true);
        reader.setAlignment(Pos.CENTER);

        Label ayah = new Label();
        ayah.textProperty().bind(Bindings.createStringBinding(() -> {
            AudioTrack track = player.trackProperty().get();
            return track == null ? "" : track.ayah() == 0 ? "Opening track" : "Ayah " + track.ayah();
        }, player.trackProperty()));

        Button play = new Button("Play");
        play.setId("play");
        play.getStyleClass().add("primary-button");
        play.disableProperty().bind(player.canPlayProperty().not());
        play.setOnAction(event -> player.play());
        Button pause = new Button("Pause");
        pause.setId("pause");
        pause.disableProperty().bind(player.stateProperty().isNotEqualTo(SurahPlayer.State.PLAYING));
        pause.setOnAction(event -> player.pause());
        Button previous = new Button("Previous ayah");
        previous.setId("previous");
        previous.disableProperty().bind(player.canPreviousProperty().not());
        previous.setOnAction(event -> player.previousAyah());
        Button next = new Button("Next ayah");
        next.setId("next");
        next.disableProperty().bind(player.canNextProperty().not());
        next.setOnAction(event -> player.nextAyah());
        FlowPane controls = new FlowPane(10, 10, previous, play, pause, next);
        controls.setAlignment(Pos.CENTER);

        Slider progress = new Slider(0, 1, 0);
        progress.setId("progress");
        progress.setAccessibleText("Playback position");
        progress.disableProperty().bind(player.durationProperty().lessThanOrEqualTo(0)
                .or(player.stateProperty().isNotEqualTo(SurahPlayer.State.PLAYING)
                        .and(player.stateProperty().isNotEqualTo(SurahPlayer.State.PAUSED))));
        progress.maxProperty().bind(Bindings.max(1, player.durationProperty()));
        player.positionProperty().addListener((obs, oldPosition, newPosition) -> {
            if (!progress.isValueChanging() && !progress.isPressed()) {
                updatingSlider = true;
                progress.setValue(newPosition.doubleValue());
                updatingSlider = false;
            }
        });
        // Mouse clicks, drag release and keyboard seeking all work without seeking on time updates.
        progress.setOnMouseReleased(event -> player.seek(progress.getValue()));
        progress.valueChangingProperty().addListener((obs, wasChanging, changing) -> {
            if (!changing && !updatingSlider) player.seek(progress.getValue());
        });
        progress.setOnKeyReleased(event -> {
            switch (event.getCode()) {
                case LEFT, RIGHT, HOME, END, PAGE_UP, PAGE_DOWN -> player.seek(progress.getValue());
                default -> { }
            }
        });
        Label elapsed = new Label();
        elapsed.textProperty().bind(Bindings.createStringBinding(
                () -> formatTime(player.positionProperty().get()), player.positionProperty()));
        Label total = new Label();
        total.textProperty().bind(Bindings.createStringBinding(
                () -> formatTime(player.durationProperty().get()), player.durationProperty()));
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        VBox timeline = new VBox(6, progress, new HBox(elapsed, space, total));
        timeline.setMaxWidth(540);

        Label status = new Label();
        status.setId("status");
        status.textProperty().bind(player.messageProperty());
        status.setWrapText(true);
        status.setAlignment(Pos.CENTER);
        status.setMaxWidth(540);
        status.getStyleClass().add("status");
        player.stateProperty().addListener((obs, oldState, state) ->
                status.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("error"),
                        state == SurahPlayer.State.ERROR));
        notice.setWrapText(true);
        notice.getStyleClass().add("notice");
        notice.setAlignment(Pos.CENTER);
        notice.managedProperty().bind(notice.textProperty().isNotEmpty());
        notice.visibleProperty().bind(notice.managedProperty());

        root = new VBox(20, heading, surah, reader, ayah, timeline, controls, status, notice);
        root.setAlignment(Pos.CENTER);
        root.setPadding(new Insets(30));
        root.getStyleClass().add("player-panel");
    }

    static String formatTime(double seconds) {
        if (!Double.isFinite(seconds) || seconds < 0) return "0:00";
        long total = (long) seconds;
        return "%d:%02d".formatted(total / 60, total % 60);
    }

    public VBox getView() { return root; }
    public void setSurahName(String name) { surah.setText(name); }
    public void setReaderName(String name) { reader.setText(name); }
    public void showNotice(String message) { notice.setText(message); }
}
