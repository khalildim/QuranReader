package org.quranreader.ui;

import javafx.beans.binding.Bindings;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import org.quranreader.AppInfo;

public final class UpdatesPane extends VBox implements AutoCloseable {
    private final CheckBox automatic;
    private final UpdateController controller;
    public UpdatesPane(I18n i18n, UpdateController controller, Runnable install) {
        super(10);
        this.controller = controller;
        Label heading = new Label(i18n.text("updates")); heading.getStyleClass().add("section-title");
        Label current = new Label(i18n.text("aboutVersion", AppInfo.version()));
        automatic = new CheckBox(i18n.text("updatesAutomatic")); automatic.setWrapText(true);
        automatic.selectedProperty().bindBidirectional(controller.automaticProperty());
        Label status = new Label(); status.setId("update-status"); status.setWrapText(true);
        status.textProperty().bind(Bindings.createStringBinding(() ->
                i18n.text("update" + controller.stateProperty().get().name(), controller.versionProperty().get()),
                controller.stateProperty(), controller.versionProperty()));
        ProgressBar progress = new ProgressBar(); progress.setMaxWidth(Double.MAX_VALUE);
        progress.progressProperty().bind(controller.progressProperty());
        progress.visibleProperty().bind(controller.stateProperty().isEqualTo(UpdateController.State.DOWNLOADING));
        progress.managedProperty().bind(progress.visibleProperty());
        Button check = new Button(i18n.text("updatesCheck")); check.setOnAction(e -> controller.check());
        check.disableProperty().bind(Bindings.createBooleanBinding(() -> controller.busy()
                || controller.stateProperty().get() == UpdateController.State.READY, controller.stateProperty()));
        Button download = new Button(i18n.text("updatesDownload")); download.setOnAction(e -> controller.download());
        download.visibleProperty().bind(controller.stateProperty().isEqualTo(UpdateController.State.AVAILABLE));
        download.managedProperty().bind(download.visibleProperty());
        Button cancel = new Button(i18n.text("cancel")); cancel.setOnAction(e -> controller.cancel());
        cancel.visibleProperty().bind(controller.stateProperty().isEqualTo(UpdateController.State.DOWNLOADING)
                .or(controller.stateProperty().isEqualTo(UpdateController.State.CHECKING)));
        cancel.managedProperty().bind(cancel.visibleProperty());
        Button apply = new Button(i18n.text("updatesInstall")); apply.setOnAction(e -> install.run());
        apply.getStyleClass().add("primary");
        apply.visibleProperty().bind(controller.stateProperty().isEqualTo(UpdateController.State.READY));
        apply.managedProperty().bind(apply.visibleProperty());
        getChildren().addAll(heading, current, automatic, status, progress, new FlowPane(10, 8, check, download, cancel, apply));
    }
    @Override public void close() { automatic.selectedProperty().unbindBidirectional(controller.automaticProperty()); }
}
