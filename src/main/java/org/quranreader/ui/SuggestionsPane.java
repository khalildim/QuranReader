package org.quranreader.ui;

import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import org.quranreader.net.FeedbackClient;

public final class SuggestionsPane extends VBox implements AutoCloseable {
    private final TextArea message = new TextArea();
    private final FeedbackController controller;

    public SuggestionsPane(I18n i18n, FeedbackController controller) {
        super(14);
        this.controller = controller;
        setPadding(new Insets(26));
        Label heading = new Label(i18n.text("suggestions"));
        heading.getStyleClass().add("section-title");
        Label description = new Label(i18n.text("suggestionsDirectHelp"));
        description.setWrapText(true);
        message.setId("suggestion-message");
        message.setPromptText(i18n.text("suggestionPrompt"));
        message.setAccessibleText(i18n.text("suggestions"));
        message.setWrapText(true);
        message.setPrefRowCount(10);
        message.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().length() <= FeedbackClient.MAX_LENGTH ? change : null));
        message.textProperty().bindBidirectional(controller.draftProperty());
        message.editableProperty().bind(controller.sendingProperty().not());
        VBox.setVgrow(message, Priority.ALWAYS);
        Label count = new Label();
        count.textProperty().bind(message.textProperty().length().asString("%d / " + FeedbackClient.MAX_LENGTH));
        count.getStyleClass().add("muted");
        Label status = new Label();
        status.textProperty().bind(Bindings.createStringBinding(
                () -> i18n.text(controller.statusProperty().get()), controller.statusProperty()));
        status.setWrapText(true); status.getStyleClass().add("muted");
        Button send = new Button(i18n.text("suggestionSend"));
        send.setId("suggestion-send"); send.getStyleClass().add("primary");
        send.disableProperty().bind(Bindings.createBooleanBinding(
                () -> controller.sendingProperty().get() || message.getText().isBlank() || !controller.configured(),
                controller.sendingProperty(), message.textProperty()));
        send.setOnAction(e -> controller.submit());
        getChildren().addAll(heading, description, message, count, send, status);
    }
    @Override public void close() { message.textProperty().unbindBidirectional(controller.draftProperty()); }
}
