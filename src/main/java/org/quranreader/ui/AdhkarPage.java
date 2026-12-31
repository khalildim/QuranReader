package org.quranreader.ui;

import java.util.*;
import javafx.beans.value.ChangeListener;
import javafx.geometry.*;
import javafx.scene.Group;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.TextAlignment;
import org.quranreader.data.Adhkar;

/** One dhikr at a time with a bead counter, facing the whole collection and the reminder settings. */
public final class AdhkarPage extends Spread implements AdhkarPages {
    private final I18n i18n;
    private final DuaController controller;
    private final Adhkar adhkar;
    private final Label text=new Label(),reference=new Label(),note=new Label(),progress=heading(""),problem=new Label();
    private final BeadCounter counter=new BeadCounter();
    private final Button previous,next;
    private final ToggleGroup periods=new ToggleGroup();
    private final ListView<Adhkar.Dhikr> list=new ListView<>();
    private final Set<Row> rows=Collections.newSetFromMap(new WeakHashMap<>());
    private final CheckBox enabled;
    private final Spinner<Integer> interval,duration;
    private final ScrollPane reading;
    private final ChangeListener<String> statusListener;
    private final ChangeListener<Number> countListener;
    private Adhkar.Period period;
    private boolean updating;

    public AdhkarPage(I18n i18n,DuaController controller) {
        super(i18n.text("duaReadOne"),i18n.text("duaReadAll"),.575);
        this.i18n=i18n;this.controller=controller;adhkar=controller.adhkar();
        var choices=new FlowPane(8,8);choices.setMinHeight(Region.USE_PREF_SIZE);
        for(var value:Adhkar.Period.values()) {
            var button=new ToggleButton(i18n.text(AdhkarView.title(value)));button.setUserData(value);button.setToggleGroup(periods);
            button.setId("adhkar-"+value.name().toLowerCase(Locale.ROOT));choices.getChildren().add(button);
        }
        periods.selectedToggleProperty().addListener((o,old,value)->{
            if(value==null)periods.selectToggle(old);else showPeriod((Adhkar.Period)value.getUserData());
        });
        text.setId("dhikr-text");text.getStyleClass().add("dhikr-text");
        for(var label:List.of(text,reference,note)) {
            label.setWrapText(true);label.setMinWidth(0);label.setMaxWidth(Double.MAX_VALUE);label.setAlignment(Pos.CENTER);label.setTextAlignment(TextAlignment.CENTER);
            // A label squeezed by a short window would end in an ellipsis; the passage scrolls instead.
            label.setMinHeight(Region.USE_PREF_SIZE);
        }
        // Right-to-left paragraphs keep final punctuation on the correct side in both interface languages.
        text.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
        reference.getStyleClass().add("muted");note.getStyleClass().add("muted");note.managedProperty().bind(note.textProperty().isNotEmpty());
        var source=new Hyperlink(i18n.text("duaSourceShort"));source.setId("dhikr-source");
        source.setOnAction(e->{if(current()!=null)DuasPane.viewSource(getScene(),i18n,current());});
        var passage=new VBox(8,text,reference,note,source);passage.setAlignment(Pos.CENTER);passage.setPadding(new Insets(10,14,10,14));
        reading=scroll(passage);reading.setFitToHeight(true);
        previous=button("duaPrevious",()->move(-1));next=button("duaNext",()->move(1));previous.setId("dhikr-previous");next.setId("dhikr-next");
        counter.setOnAction(e->count());
        // A group takes the scaled size, so a short window leaves more room for the text.
        var controls=new HBox(22,previous,new Group(counter),next);
        first.heightProperty().addListener((o,old,value)->{double scale=value.doubleValue()<480?.8:1;counter.setScaleX(scale);counter.setScaleY(scale);});
        controls.setAlignment(Pos.CENTER);controls.setMinHeight(Region.USE_PREF_SIZE);
        first.getChildren().addAll(choices,reading,controls);first.setSpacing(6);

        var restart=button("adhkarRestart",()->run(()->{adhkar.restart(period);controller.progressed();list.getSelectionModel().selectFirst();refresh();}));
        restart.setId("adhkar-restart");restart.setMinWidth(Region.USE_PREF_SIZE);progress.setId("adhkar-progress");
        var gap=new Region();HBox.setHgrow(gap,Priority.ALWAYS);
        var heading=new HBox(12,progress,gap,restart);heading.setAlignment(Pos.CENTER_LEFT);heading.setMinHeight(Region.USE_PREF_SIZE);
        list.setId("adhkar-list");list.getStyleClass().add("adhkar-list");list.setFixedCellSize(54);VBox.setVgrow(list,Priority.ALWAYS);list.setMinHeight(0);
        list.setCellFactory(view->{var row=new Row();rows.add(row);return row;});
        list.getSelectionModel().selectedItemProperty().addListener((o,old,value)->{if(value!=null)showDhikr();});
        problem.setWrapText(true);problem.setId("adhkar-problem");problem.managedProperty().bind(problem.textProperty().isNotEmpty());
        var state=controller.library().state();
        enabled=new CheckBox(i18n.text("duaEnable"));enabled.setId("dua-enabled");enabled.setSelected(state.enabled());enabled.setOnAction(e->apply());
        interval=spinner(1,1440,state.intervalMinutes(),"dua-interval","duaInterval");duration=spinner(3,120,state.displaySeconds(),"dua-duration","duaDuration");
        var preview=button("duaPreviewShort",()->{if(current()!=null)controller.preview(current());});preview.setId("dhikr-preview");
        var manage=button("duaManage",this::manage);manage.setId("dua-manage");
        var settings=new VBox(10,enabled,new FlowPane(14,8,field("duaEveryMinutes",interval),field("duaShowSeconds",duration)),new FlowPane(8,8,preview,manage),problem);
        settings.getStyleClass().add("ruled-above");settings.setMinHeight(Region.USE_PREF_SIZE);
        second.getChildren().addAll(heading,list,settings);second.setSpacing(8);
        statusListener=(o,old,value)->problem.setText(value.isEmpty()?"":i18n.text(value));
        controller.statusProperty().addListener(statusListener);statusListener.changed(null,"",controller.statusProperty().get());
        // Counts also change on a reminder and with the day; the passage being read keeps its place.
        countListener=(o,old,value)->{list.refresh();if(current()!=null)showCount();};
        controller.countedProperty().addListener(countListener);
        open(adhkar.nearest());
    }
    private final class Row extends ListCell<Adhkar.Dhikr> {
        private final Label words=new Label(),state=new Label();
        private final HBox row;
        Row() {
            words.getStyleClass().add("adhkar-words");words.setMinWidth(0);words.setMaxWidth(Double.MAX_VALUE);words.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
            words.setAlignment(Pos.CENTER_LEFT);HBox.setHgrow(words,Priority.ALWAYS);state.setMinWidth(USE_PREF_SIZE);
            row=new HBox(12,words,state);row.setAlignment(Pos.CENTER_LEFT);row.setMinWidth(0);row.setPrefWidth(1);
            setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        }
        @Override protected void updateItem(Adhkar.Dhikr item,boolean empty) {
            super.updateItem(item,empty);if(empty||item==null){setGraphic(null);setAccessibleText(null);return;}
            words.setText(item.text().replace('\n',' '));state.setText(adhkar.isRead(item)?"✓":adhkar.count(item)+" / "+item.count());
            setAccessibleText(item.text());setGraphic(row);
        }
    }
    private Button button(String key,Runnable action){var button=new Button(i18n.text(key));button.setOnAction(e->action.run());return button;}
    private HBox field(String key,Spinner<Integer> spinner) {
        var label=new Label(i18n.text(key));label.setLabelFor(spinner);var box=new HBox(8,label,spinner);box.setAlignment(Pos.CENTER_LEFT);return box;
    }
    private Spinner<Integer> spinner(int least,int most,int value,String id,String name) {
        var spinner=new Spinner<Integer>(least,most,value);spinner.setId(id);spinner.setEditable(true);spinner.setPrefWidth(92);spinner.setAccessibleText(i18n.text(name));
        spinner.getEditor().setTextFormatter(new TextFormatter<String>(change->change.getControlNewText().matches("\\d{0,4}")?change:null));
        spinner.valueProperty().addListener((o,old,now)->{if(now==null)spinner.getValueFactory().setValue(old);else apply();});
        return spinner;
    }
    private Adhkar.Dhikr current(){return list.getSelectionModel().getSelectedItem();}
    @Override public void open(Adhkar.Period value) {
        periods.getToggles().stream().filter(t->t.getUserData()==value).findFirst().ifPresent(periods::selectToggle);
    }
    private void showPeriod(Adhkar.Period value) {
        period=value;var entries=adhkar.entries(value);list.getItems().setAll(entries);
        // Continue where the reader stopped.
        int index=0;while(index<entries.size()-1&&adhkar.isRead(entries.get(index)))index++;
        list.getSelectionModel().select(index);list.scrollTo(Math.max(0,index-2));refresh();
    }
    private void showDhikr() {
        var dhikr=current();boolean arabic=i18n.arabic();int length=dhikr.text().length();
        text.setText(dhikr.text());text.setStyle("-fx-font-size: "+(length>330?21:length>170?25:31)+"px;");
        reference.setText(dhikr.grade(arabic)+" · "+dhikr.reference(arabic));note.setText(dhikr.note(arabic));
        reading.setVvalue(0);
        int index=list.getSelectionModel().getSelectedIndex();previous.setDisable(index<=0);next.setDisable(index>=list.getItems().size()-1);
        showCount();
    }
    private void showCount() {
        var dhikr=current();int count=adhkar.count(dhikr);
        for(var row:rows)if(!row.isEmpty()&&dhikr.equals(row.getItem()))
            row.state.setText(adhkar.isRead(dhikr)?"✓":count+" / "+dhikr.count());
        counter.show(count,dhikr.count(),i18n.text("countOf",dhikr.count()),i18n.text("adhkarCount",count,dhikr.count()));
        progress.setText(i18n.text("adhkarProgress",adhkar.readCount(period),adhkar.entries(period).size()));
    }
    private void refresh(){list.refresh();showDhikr();}
    /** A finished dhikr is left with one more press, so the last bead can be seen first. */
    private void count() {
        var dhikr=current();if(dhikr==null)return;
        if(adhkar.isRead(dhikr)){move(1);return;}
        run(()->{adhkar.recite(dhikr);showCount();if(adhkar.isRead(dhikr))controller.progressed();});
    }
    private void move(int direction) {
        int index=Math.clamp(list.getSelectionModel().getSelectedIndex()+direction,0,list.getItems().size()-1);
        list.getSelectionModel().select(index);list.scrollTo(Math.max(0,index-2));
    }
    private void apply() {
        if(updating||interval==null||duration==null)return;
        run(()->{controller.library().settings(enabled.isSelected(),interval.getValue(),duration.getValue());controller.changed();});
    }
    private void run(Runnable action) {
        try {problem.setText("");action.run();} catch(RuntimeException e){problem.setText(i18n.text("duaSaveError"));}
    }
    /** Personal duas, reminder times and hadith sources keep their complete form in a window of their own. */
    private void manage() {
        try(var pane=new DuasPane(i18n,controller)) {
            pane.open(null);LayoutSupport.window(getScene(),i18n,i18n.text("duas"),pane,900,720).showAndWait();
        }
        settingsChanged();refresh();
    }
    @Override public void settingsChanged() {
        var state=controller.library().state();updating=true;
        enabled.setSelected(state.enabled());interval.getValueFactory().setValue(state.intervalMinutes());duration.getValueFactory().setValue(state.displaySeconds());
        updating=false;
    }
    @Override public void close(){controller.statusProperty().removeListener(statusListener);controller.countedProperty().removeListener(countListener);}
}
