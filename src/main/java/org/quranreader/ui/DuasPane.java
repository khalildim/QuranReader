package org.quranreader.ui;

import javafx.beans.value.ChangeListener;
import javafx.geometry.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import org.quranreader.data.*;

public final class DuasPane extends ScrollPane implements AdhkarPages {
    private final I18n i18n;
    private final DuaController controller;
    private final ListView<DuaLibrary.Entry> list=new ListView<>();
    private final CheckBox enabled;
    private final Spinner<Integer> interval;
    private final Label status=new Label(),savedSettings=new Label();
    private final ChangeListener<String> statusListener;
    private final ChangeListener<Number> countListener=(o,old,value)->updateCounts();
    private final VBox body=new VBox(8),daily;
    private final ToggleGroup collections=new ToggleGroup();
    public DuasPane(I18n i18n,DuaController controller) {
        this.i18n=i18n;this.controller=controller;
        setFitToWidth(true);setHbarPolicy(ScrollBarPolicy.NEVER);setMinSize(0,0);setId("duas-pane");
        var title=label("duas");title.getStyleClass().add("surah-heading");
        var description=label("duaDescription");description.getStyleClass().add("muted");
        enabled=new CheckBox(i18n.text("duaEnable"));enabled.setWrapText(true);enabled.setId("dua-enabled");enabled.setSelected(controller.library().state().enabled());
        interval=new Spinner<Integer>(1,1440,controller.library().state().intervalMinutes());interval.setEditable(true);interval.setId("dua-interval");
        interval.setAccessibleText(i18n.text("duaInterval"));interval.setPrefWidth(95);
        var duration=new Spinner<Integer>(3,120,controller.library().state().displaySeconds());duration.setEditable(true);duration.setId("dua-duration");
        duration.setAccessibleText(i18n.text("duaDuration"));duration.setPrefWidth(95);
        var save=button("duaSaveSettings",()->{
            try {
                int minutes=Integer.parseInt(interval.getEditor().getText().strip());
                int seconds=Integer.parseInt(duration.getEditor().getText().strip());
                controller.library().settings(enabled.isSelected(),minutes,seconds);controller.changed();refreshSettings();
            } catch(IllegalArgumentException e){error("duaInvalidTiming");}
            catch(RuntimeException e){error("duaSaveError");}
        });save.setId("dua-save-settings");
        var settings=new FlowPane(14,8,timingField("duaEveryMinutes",interval),timingField("duaShowSeconds",duration),save);
        status.setWrapText(true);status.setId("dua-status");savedSettings.setWrapText(true);
        savedSettings.getStyleClass().add("muted");
        status.visibleProperty().bind(status.textProperty().isNotEmpty());status.managedProperty().bind(status.visibleProperty());
        statusListener=(o,old,value)->status.setText(value.isEmpty()?"":i18n.text(value));
        controller.countedProperty().addListener(countListener);
        controller.statusProperty().addListener(statusListener);statusListener.changed(null,"",controller.statusProperty().get());
        list.setId("dua-list");list.setPrefHeight(380);list.setPlaceholder(label("duaEmpty"));
        list.setCellFactory(view->{
            var passage=new PassageView(false);
            return new WrappedCell<>(list,passage){
                @Override protected void show(DuaLibrary.Entry entry) {
                    String preview=entry.text().length()>180?entry.text().substring(0,180)+"…":entry.text();
                    passage.show(preview,controller.source(entry,i18n),controller.library().isQuran(entry));
                }
            };
        });
        var add=button("duaAdd",()->edit(null));add.setId("dua-add");
        var addQuran=menuItem("duaAddQuran",()->{
            try {
                var selected=list.getSelectionModel().getSelectedItem();
                int count=controller.library().addQuranDuas();
                if(count>0){controller.changed();refresh(selected==null?null:selected.id());}
                status.setText(i18n.text(count==0?"duaQuranPresent":"duaQuranAdded",count));
            } catch(RuntimeException e){error("duaSaveError");}
        });addQuran.setId("dua-add-quran");
        var addSunnah=menuItem("duaAddSunnah",()->{
            try {
                var selected=list.getSelectionModel().getSelectedItem();
                int count=controller.library().addSunnahDuas();
                if(count>0){controller.changed();refresh(selected==null?null:selected.id());}
                status.setText(i18n.text(count==0?"duaSunnahPresent":"duaSunnahAdded",count));
            } catch(RuntimeException e){error("duaSaveError");}
        });addSunnah.setId("dua-add-sunnah");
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
        compactButton(up,"↑","duaUp");compactButton(down,"↓","duaDown");
        var preview=button("duaPreview",()->{var entry=list.getSelectionModel().getSelectedItem();if(entry!=null)controller.preview(entry);});preview.setId("dua-preview");
        var source=button("duaSource",this::viewSource);source.setId("dua-source");
        compactButton(preview,i18n.text("duaPreviewShort"),"duaPreview");compactButton(source,i18n.text("duaSourceShort"),"duaSource");
        Runnable buttons=()->{
            int index=list.getSelectionModel().getSelectedIndex();boolean none=index<0||index>=list.getItems().size();
            edit.setDisable(none);remove.setDisable(none);preview.setDisable(none);
            up.setDisable(index<=0);down.setDisable(none||index>=list.getItems().size()-1);
            add.setDisable(list.getItems().size()>=DuaLibrary.MAX_ENTRIES);
            addQuran.setDisable(list.getItems().size()>=DuaLibrary.MAX_ENTRIES);
            addSunnah.setDisable(list.getItems().size()>=DuaLibrary.MAX_ENTRIES);
            source.setDisable(none||controller.library().sunnah().source(list.getItems().get(index)).isEmpty());
        };
        list.getSelectionModel().selectedIndexProperty().addListener((o,old,value)->buttons.run());
        list.getSelectionModel().selectedItemProperty().addListener((o,old,value)->buttons.run());
        var imports=new MenuButton(i18n.text("duaImport"),null,addQuran,addSunnah);imports.setId("dua-import");
        var tools=new FlowPane(6,6,add,imports,edit,remove,up,down,preview,source);tools.getStyleClass().add("dua-toolbar");
        tools.setId("dua-toolbar");
        var note=label("duaPreserved");note.getStyleClass().add("muted");
        var help=new TitledPane(i18n.text("duaHelp"),new VBox(8,description,label("duaSequence"),note));
        help.setId("dua-help");help.setExpanded(false);help.setAnimated(false);
        var heading=new FlowPane(18,6,title,enabled);heading.setAlignment(Pos.CENTER_LEFT);
        daily=new VBox(8,tools,list,help);
        var choices=new FlowPane(6,6);
        for(var period:Adhkar.Period.values())choices.getChildren().add(collection(AdhkarView.title(period),period));
        choices.getChildren().add(collection("adhkarDuas",null));
        choices.getStyleClass().add("dua-collections");
        // One collection is always shown, so choosing the current one again must not clear it.
        collections.selectedToggleProperty().addListener((o,old,value)->{if(value==null)collections.selectToggle(old);else showCollection();});
        var box=new VBox(8,heading,settings,savedSettings,status,choices,body);
        box.setPadding(new Insets(16));box.setMaxWidth(1100);LayoutSupport.prepareForm(box);setContent(box);
        refresh(null);refreshSettings();buttons.run();
        open(controller.adhkar().current().orElse(null));
    }
    /** Shows the adhkar of a period, or the personal duas for null. */
    public void open(Adhkar.Period period) {
        collections.getToggles().stream().filter(t->t.getUserData()==period).findFirst().ifPresent(collections::selectToggle);
    }
    private ToggleButton collection(String key,Adhkar.Period period) {
        var button=new ToggleButton(i18n.text(key));button.setUserData(period);button.setToggleGroup(collections);
        button.setId("dua-collection-"+(period==null?"duas":period.name().toLowerCase(java.util.Locale.ROOT)));return button;
    }
    private void showCollection() {
        var period=(Adhkar.Period)collections.getSelectedToggle().getUserData();
        body.getChildren().setAll(period==null?daily:new AdhkarView(i18n,controller,period,this::viewSource));
        if(period==null)LayoutSupport.prepareForm(daily);
        body.setMinHeight(0);
    }
    private Label label(String key){var label=new Label(i18n.text(key));label.setWrapText(true);return label;}
    private Button button(String key,Runnable action){var button=new Button(i18n.text(key));button.setOnAction(e->action.run());return button;}
    private MenuItem menuItem(String key,Runnable action){var item=new MenuItem(i18n.text(key));item.setOnAction(e->action.run());return item;}
    private HBox timingField(String key,Spinner<Integer> spinner){
        var label=label(key);label.setLabelFor(spinner);var row=new HBox(6,label,spinner);row.setAlignment(Pos.CENTER_LEFT);return row;
    }
    private void compactButton(Button button,String text,String fullLabel){
        button.setText(text);button.setTooltip(new Tooltip(i18n.text(fullLabel)));button.setAccessibleText(i18n.text(fullLabel));
    }
    /** Reflects reminder settings changed outside this page, such as from the tray menu. */
    public void settingsChanged() {
        enabled.setSelected(controller.library().state().enabled());
        interval.getValueFactory().setValue(controller.library().state().intervalMinutes());refreshSettings();
    }
    private void refreshSettings(){var state=controller.library().state();savedSettings.setText(state.enabled()?i18n.text("duaActive",state.intervalMinutes(),state.displaySeconds()):i18n.text("duaOff"));}
    private void refresh(String id) {
        list.getItems().setAll(controller.library().state().entries());
        var selected=list.getItems().stream().filter(e->e.id().equals(id)).findFirst();
        if(selected.isPresent())list.getSelectionModel().select(selected.get());else list.getSelectionModel().selectFirst();
        list.scrollTo(list.getSelectionModel().getSelectedIndex());
    }
    private void move(int direction){var selected=list.getSelectionModel().getSelectedItem();if(selected!=null)mutate(()->controller.library().move(selected.id(),direction),selected.id());}
    private void mutate(Runnable action,String id){try{action.run();controller.changed();refresh(id);}catch(RuntimeException e){error("duaSaveError");}}
    private void viewSource() {
        var entry=list.getSelectionModel().getSelectedItem();if(entry==null)return;
        controller.library().sunnah().source(entry).ifPresent(source->
            sourceDialog(source.reference(i18n.arabic())+"\n"+source.grade(i18n.arabic())
                    +"\n\n"+source.text()+"\n\n"+source.note(i18n.arabic())+"\n\n"+String.join("\n",source.sourceUrls())
                    +"\n\n"+i18n.text("duaSelectionSource",source.number())+"\n"+controller.library().sunnah().selectionUrl()));
    }
    private void viewSource(Adhkar.Dhikr dhikr){viewSource(getScene(),i18n,dhikr);}
    static void viewSource(javafx.scene.Scene owner,I18n i18n,Adhkar.Dhikr dhikr) {
        boolean arabic=i18n.arabic();
        sourceDialog(owner,i18n,dhikr.reference(arabic)+"\n"+dhikr.grade(arabic)+"\n\n"+dhikr.text()+"\n\n"
                +(dhikr.note(arabic).isBlank()?"":dhikr.note(arabic)+"\n\n")+dhikr.sourceUrl());
    }
    private void sourceDialog(String text){sourceDialog(getScene(),i18n,text);}
    private static void sourceDialog(javafx.scene.Scene owner,I18n i18n,String text) {
        var dialog=new Dialog<Void>();dialog.setTitle(i18n.text("duaSource"));LayoutSupport.theme(dialog,owner);dialog.setHeaderText(null);dialog.setResizable(true);
        var details=new TextArea(text);
        details.setId("dua-source-details");details.setEditable(false);details.setWrapText(true);details.setPrefRowCount(16);
        dialog.getDialogPane().setContent(details);dialog.getDialogPane().setPrefWidth(650);
        dialog.getDialogPane().getButtonTypes().setAll(new ButtonType(i18n.text("duaClose"),ButtonBar.ButtonData.CANCEL_CLOSE));
        dialog.showAndWait();
    }
    private void edit(DuaLibrary.Entry entry) {
        Dialog<Void> dialog=new Dialog<>();dialog.setTitle(i18n.text(entry==null?"duaAdd":"duaEdit"));decorate(dialog);dialog.setResizable(true);
        var text=new TextArea(entry==null?"":entry.text());text.setWrapText(true);text.setPrefRowCount(7);text.setId("dua-editor-text");
        text.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);text.setAccessibleText(i18n.text("duaText"));
        text.setTextFormatter(new TextFormatter<String>(change->change.getControlNewText().length()<=DuaLibrary.MAX_TEXT?change:null));
        var reference=new TextField(entry==null?"":entry.reference());reference.setId("dua-editor-reference");reference.setPromptText(i18n.text("duaReference"));
        reference.setTextFormatter(new TextFormatter<String>(change->change.getControlNewText().length()<=DuaLibrary.MAX_REFERENCE?change:null));
        var failure=new Label();failure.setWrapText(true);
        var content=new VBox(10,label("duaText"),text,label("duaReference"),reference,label("duaPersonalNote"),failure);
        dialog.getDialogPane().setContent(LayoutSupport.scrollForm(content));
        dialog.getDialogPane().setPrefSize(Math.min(620,getScene().getWidth()-40),Math.min(600,getScene().getHeight()-60));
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
        LayoutSupport.theme(dialog,getScene());
        dialog.getDialogPane().setNodeOrientation(i18n.arabic()?NodeOrientation.RIGHT_TO_LEFT:NodeOrientation.LEFT_TO_RIGHT);
        dialog.setHeaderText(null);
    }
    private void error(String key){var alert=new Alert(Alert.AlertType.ERROR,i18n.text(key));decorate(alert);alert.showAndWait();}
    private void updateCounts(){for(var node:body.getChildren())if(node instanceof AdhkarView view)view.update();}
    @Override public void close(){controller.statusProperty().removeListener(statusListener);controller.countedProperty().removeListener(countListener);}
}
