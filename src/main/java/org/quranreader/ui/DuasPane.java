package org.quranreader.ui;

import javafx.beans.value.ChangeListener;
import javafx.geometry.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import org.quranreader.data.DuaLibrary;

public final class DuasPane extends ScrollPane implements AutoCloseable {
    private final I18n i18n;
    private final DuaController controller;
    private final ListView<DuaLibrary.Entry> list=new ListView<>();
    private final Label status=new Label(),savedSettings=new Label();
    private final ChangeListener<String> statusListener;
    public DuasPane(I18n i18n,DuaController controller) {
        this.i18n=i18n;this.controller=controller;
        setFitToWidth(true);setId("duas-pane");
        var title=label("duas");title.getStyleClass().add("surah-heading");
        var description=label("duaDescription");description.getStyleClass().add("muted");
        var enabled=new CheckBox(i18n.text("duaEnable"));enabled.setId("dua-enabled");enabled.setSelected(controller.library().state().enabled());
        var interval=new Spinner<Integer>(1,1440,controller.library().state().intervalMinutes());interval.setEditable(true);interval.setId("dua-interval");
        interval.setAccessibleText(i18n.text("duaInterval"));interval.setPrefWidth(130);
        var duration=new Spinner<Integer>(3,120,controller.library().state().displaySeconds());duration.setEditable(true);duration.setId("dua-duration");
        duration.setAccessibleText(i18n.text("duaDuration"));duration.setPrefWidth(130);
        var save=button("duaSaveSettings",()->{
            try {
                int minutes=Integer.parseInt(interval.getEditor().getText().strip());
                int seconds=Integer.parseInt(duration.getEditor().getText().strip());
                controller.library().settings(enabled.isSelected(),minutes,seconds);controller.changed();refreshSettings();
            } catch(IllegalArgumentException e){error("duaInvalidTiming");}
            catch(RuntimeException e){error("duaSaveError");}
        });save.setId("dua-save-settings");
        var settings=new FlowPane(10,10,label("duaInterval"),interval,label("duaDuration"),duration,save);
        status.setWrapText(true);status.setId("dua-status");savedSettings.setWrapText(true);
        statusListener=(o,old,value)->status.setText(value.isEmpty()?"":i18n.text(value));
        controller.statusProperty().addListener(statusListener);statusListener.changed(null,"",controller.statusProperty().get());
        list.setId("dua-list");list.setPrefHeight(300);list.setPlaceholder(label("duaEmpty"));
        list.setCellFactory(view->new ListCell<>(){
            {setWrapText(true);setPrefWidth(0);}
            @Override protected void updateItem(DuaLibrary.Entry entry,boolean empty) {
                super.updateItem(entry,empty);
                if(empty||entry==null){setText(null);return;}
                String preview=entry.text().length()>180?entry.text().substring(0,180)+"…":entry.text();
                setText(preview+"\n"+controller.source(entry,i18n));
            }
        });
        var add=button("duaAdd",()->edit(null));add.setId("dua-add");
        var addQuran=button("duaAddQuran",()->{
            try {
                var selected=list.getSelectionModel().getSelectedItem();
                int count=controller.library().addQuranDuas();
                if(count>0){controller.changed();refresh(selected==null?null:selected.id());}
                status.setText(i18n.text(count==0?"duaQuranPresent":"duaQuranAdded",count));
            } catch(RuntimeException e){error("duaSaveError");}
        });addQuran.setId("dua-add-quran");
        var edit=button("duaEdit",()->edit(list.getSelectionModel().getSelectedItem()));edit.setId("dua-edit");
        var remove=button("duaRemove",()->{
            var selected=list.getSelectionModel().getSelectedItem();if(selected==null)return;
            var alert=new Alert(Alert.AlertType.CONFIRMATION,i18n.text("duaDeleteConfirm"));decorate(alert);
            var yes=new ButtonType(i18n.text("duaRemove"),ButtonBar.ButtonData.OK_DONE);
            var no=new ButtonType(i18n.text("cancel"),ButtonBar.ButtonData.CANCEL_CLOSE);alert.getButtonTypes().setAll(yes,no);
            if(alert.showAndWait().orElse(no)==yes)mutate(()->controller.library().remove(selected.id()),null);
        });remove.setId("dua-remove");
        var up=button("duaUp",()->move(-1));var down=button("duaDown",()->move(1));
        up.setId("dua-up");down.setId("dua-down");
        var preview=button("duaPreview",()->{var entry=list.getSelectionModel().getSelectedItem();if(entry!=null)controller.preview(entry);});preview.setId("dua-preview");
        Runnable buttons=()->{
            int index=list.getSelectionModel().getSelectedIndex();boolean none=index<0;
            edit.setDisable(none);remove.setDisable(none);preview.setDisable(none);
            up.setDisable(index<=0);down.setDisable(none||index>=list.getItems().size()-1);
            add.setDisable(list.getItems().size()>=DuaLibrary.MAX_ENTRIES);
            addQuran.setDisable(list.getItems().size()>=DuaLibrary.MAX_ENTRIES);
        };
        list.getSelectionModel().selectedIndexProperty().addListener((o,old,value)->buttons.run());
        var addTools=new FlowPane(8,8,add,addQuran);
        var tools=new FlowPane(8,8,edit,remove,up,down,preview);
        var note=label("duaPreserved");note.getStyleClass().add("muted");
        var box=new VBox(14,title,description,addTools,enabled,settings,savedSettings,status,new Separator(),label("duaSequence"),tools,list,note);
        box.setPadding(new Insets(24));box.setMaxWidth(1000);setContent(box);
        refresh(null);refreshSettings();buttons.run();
    }
    private Label label(String key){var label=new Label(i18n.text(key));label.setWrapText(true);return label;}
    private Button button(String key,Runnable action){var button=new Button(i18n.text(key));button.setOnAction(e->action.run());return button;}
    private void refreshSettings(){var state=controller.library().state();savedSettings.setText(state.enabled()?i18n.text("duaActive",state.intervalMinutes(),state.displaySeconds()):i18n.text("duaOff"));}
    private void refresh(String id) {
        list.getItems().setAll(controller.library().state().entries());
        var selected=list.getItems().stream().filter(e->e.id().equals(id)).findFirst();
        if(selected.isPresent())list.getSelectionModel().select(selected.get());else list.getSelectionModel().selectFirst();
        list.scrollTo(list.getSelectionModel().getSelectedIndex());
    }
    private void move(int direction){var selected=list.getSelectionModel().getSelectedItem();if(selected!=null)mutate(()->controller.library().move(selected.id(),direction),selected.id());}
    private void mutate(Runnable action,String id){try{action.run();controller.changed();refresh(id);}catch(RuntimeException e){error("duaSaveError");}}
    private void edit(DuaLibrary.Entry entry) {
        Dialog<Void> dialog=new Dialog<>();dialog.setTitle(i18n.text(entry==null?"duaAdd":"duaEdit"));decorate(dialog);dialog.setResizable(true);
        var text=new TextArea(entry==null?"":entry.text());text.setWrapText(true);text.setPrefRowCount(7);text.setId("dua-editor-text");
        text.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);text.setAccessibleText(i18n.text("duaText"));
        text.setTextFormatter(new TextFormatter<String>(change->change.getControlNewText().length()<=DuaLibrary.MAX_TEXT?change:null));
        var reference=new TextField(entry==null?"":entry.reference());reference.setId("dua-editor-reference");reference.setPromptText(i18n.text("duaReference"));
        reference.setTextFormatter(new TextFormatter<String>(change->change.getControlNewText().length()<=DuaLibrary.MAX_REFERENCE?change:null));
        var failure=new Label();failure.setWrapText(true);
        var content=new VBox(10,label("duaText"),text,label("duaReference"),reference,label("duaPersonalNote"),failure);
        dialog.getDialogPane().setContent(content);dialog.getDialogPane().setPrefWidth(620);
        var save=new ButtonType(i18n.text("duaSave"),ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().setAll(save,new ButtonType(i18n.text("cancel"),ButtonBar.ButtonData.CANCEL_CLOSE));
        var saveButton=dialog.getDialogPane().lookupButton(save);saveButton.setId("dua-editor-save");
        saveButton.disableProperty().bind(text.textProperty().map(String::isBlank));
        saveButton.addEventFilter(javafx.event.ActionEvent.ACTION,event->{
            try {
                var result=entry==null?controller.library().add(text.getText(),reference.getText()):controller.library().edit(entry.id(),text.getText(),reference.getText());
                controller.changed();refresh(result.id());
            } catch(RuntimeException e){failure.setText(i18n.text("duaSaveError"));event.consume();}
        });
        dialog.showAndWait();saveButton.disableProperty().unbind();
    }
    private void decorate(Dialog<?> dialog) {
        dialog.initOwner(getScene().getWindow());dialog.getDialogPane().getStylesheets().setAll(getScene().getStylesheets());
        if(getScene().getRoot().getStyleClass().contains("dark"))dialog.getDialogPane().getStyleClass().add("dark");
        dialog.getDialogPane().setNodeOrientation(i18n.arabic()?NodeOrientation.RIGHT_TO_LEFT:NodeOrientation.LEFT_TO_RIGHT);
        dialog.setHeaderText(null);
    }
    private void error(String key){var alert=new Alert(Alert.AlertType.ERROR,i18n.text(key));decorate(alert);alert.showAndWait();}
    @Override public void close(){controller.statusProperty().removeListener(statusListener);}
}
