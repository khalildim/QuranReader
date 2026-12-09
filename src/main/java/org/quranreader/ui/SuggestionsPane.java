package org.quranreader.ui;

import java.awt.Desktop;
import java.util.concurrent.*;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import javafx.util.Duration;
import org.quranreader.data.Store;

public final class SuggestionsPane extends VBox {
    private final Store store;
    private final TextArea message = new TextArea();
    private final PauseTransition save = new PauseTransition(Duration.millis(400));

    public SuggestionsPane(I18n i18n, Store store, Executor executor) {
        super(14);
        this.store = store;
        setPadding(new Insets(26));
        Label heading = new Label(i18n.text("suggestions"));
        heading.getStyleClass().add("section-title");
        Label description = new Label(i18n.text("suggestionsHelp"));
        description.setWrapText(true);
        Label recipient = new Label(i18n.text("suggestionsRecipient", SuggestionEmail.RECIPIENT)); // hide this
        recipient.setWrapText(true);
        message.setId("suggestion-message");
        message.setPromptText(i18n.text("suggestionPrompt"));
        message.setAccessibleText(i18n.text("suggestions"));
        message.setWrapText(true);
        message.setPrefRowCount(10);
        message.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().length() <= SuggestionEmail.MAX_LENGTH ? change : null));
        message.setText(store.getPreference("suggestionDraft", ""));
        VBox.setVgrow(message, Priority.ALWAYS);
        Label count = new Label();
        count.textProperty().bind(message.textProperty().length().asString("%d / " + SuggestionEmail.MAX_LENGTH));
        count.getStyleClass().add("muted");
        Label status = new Label(i18n.text("suggestionDraftNote"));
        status.setWrapText(true);
        status.getStyleClass().add("muted");
        save.setOnFinished(e -> flush());
        message.textProperty().addListener((o, old, value) -> save.playFromStart());

        Button send = new Button(i18n.text("suggestionEmail"));
        send.setId("suggestion-email");
        send.getStyleClass().add("primary");
        send.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(
                () -> message.getText().isBlank(), message.textProperty()));
        send.setOnAction(e -> {
            flush();
            var uri = SuggestionEmail.compose(message.getText());
            status.setText(i18n.text("suggestionOpening"));
            CompletableFuture.runAsync(() -> {
                try {
                    if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.MAIL))
                        throw new IllegalStateException("No email application");
                    Desktop.getDesktop().mail(uri);
                } catch (Exception failure) {
                    throw new CompletionException(failure);
                }
            }, executor).whenComplete((unused, failure) -> Platform.runLater(() ->
                    status.setText(i18n.text(failure == null ? "suggestionOpened" : "suggestionMailError"))));
        });
        Button copy = new Button(i18n.text("suggestionCopy"));
        copy.setId("suggestion-copy");
        copy.disableProperty().bind(send.disableProperty());
        copy.setOnAction(e -> {
            flush();
            var clipboard = new ClipboardContent();
            clipboard.putString(SuggestionEmail.RECIPIENT + "\n\n" + message.getText());
            Clipboard.getSystemClipboard().setContent(clipboard);
            status.setText(i18n.text("suggestionCopied"));
        });
        getChildren().addAll(heading, description, recipient, message, count,
                new FlowPane(10, 8, send, copy), status);
    }

    /** Called before a language rebuild and before closing the database. */
    public void flush() {
        save.stop();
        store.setPreference("suggestionDraft", message.getText());
    }
}
