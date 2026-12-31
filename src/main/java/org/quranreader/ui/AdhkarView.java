package org.quranreader.ui;

import java.util.function.Consumer;
import java.util.stream.IntStream;
import javafx.geometry.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.util.StringConverter;
import org.quranreader.data.Adhkar;

/** One collection as readable cards with a repetition counter, plus the time at which reminders use it. */
final class AdhkarView extends VBox {
    private final I18n i18n;
    private final DuaController controller;
    private final Adhkar adhkar;
    private final Adhkar.Period period;
    private final Consumer<Adhkar.Dhikr> source;
    private final Label progress=new Label(),problem=new Label();
    private final VBox cards=new VBox(10);
    private final ComboBox<Integer> from,to;
    private final java.util.List<Runnable> counters=new java.util.ArrayList<>();
    private boolean updating;
    static String title(Adhkar.Period period) {
        return switch(period){case MORNING->"adhkarMorning";case EVENING->"adhkarEvening";case DAY->"adhkarDay";};
    }
    AdhkarView(I18n i18n,DuaController controller,Adhkar.Period period,Consumer<Adhkar.Dhikr> source) {
        super(10);this.i18n=i18n;this.controller=controller;this.period=period;this.source=source;adhkar=controller.adhkar();
        setId("adhkar-view");
        var timed=new CheckBox(i18n.text("adhkarTimed"));timed.setId("adhkar-timed");timed.setSelected(adhkar.settings().timed());
        from=time("adhkarFrom","adhkar-from");to=time("adhkarTo","adhkar-to");
        from.setValue(adhkar.settings().start(period));to.setValue(adhkar.settings().end(period));
        from.disableProperty().bind(timed.selectedProperty().not());to.disableProperty().bind(timed.selectedProperty().not());
        timed.setOnAction(e->apply(timed.isSelected()));
        from.setOnAction(e->apply(timed.isSelected()));to.setOnAction(e->apply(timed.isSelected()));
        var times=new FlowPane(14,8,timed,field("adhkarFrom",from),field("adhkarTo",to));times.setAlignment(Pos.CENTER_LEFT);
        if(period==Adhkar.Period.DAY) {
            var daily=new CheckBox(i18n.text("adhkarDayEnabled"));daily.setId("adhkar-daily");daily.setSelected(adhkar.daily());
            daily.setOnAction(e->run(()->{adhkar.daily(daily.isSelected());controller.changed();}));times.getChildren().setAll(daily);
        }
        var hint=new Label(i18n.text(title(period)+"Hint"));
        hint.setWrapText(true);hint.getStyleClass().add("muted");
        problem.setWrapText(true);problem.managedProperty().bind(problem.visibleProperty());problem.setVisible(false);
        problem.setId("adhkar-problem");progress.setId("adhkar-progress");progress.getStyleClass().add("adhkar-progress");
        var restart=new Button(i18n.text("adhkarRestart"));restart.setId("adhkar-restart");
        restart.setOnAction(e->run(()->{adhkar.restart(period);controller.progressed();show();}));
        var summary=new HBox(12,progress,restart);summary.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(times,problem,hint,summary,cards);
        // Fixed minimums at every level: preferred-size minimums would measure each text again per nesting level.
        setMinSize(0,0);cards.setMinSize(0,0);show();
    }
    /** Shows counts that changed on a reminder or with the day. */
    void update(){counters.forEach(Runnable::run);refreshProgress();}
    private void show(){counters.clear();cards.getChildren().setAll(adhkar.entries(period).stream().map(this::card).toList());refreshProgress();}
    private VBox card(Adhkar.Dhikr dhikr) {
        var passage=new PassageView(false);boolean arabic=i18n.arabic();
        String note=dhikr.note(arabic);
        passage.show(dhikr.text(),dhikr.grade(arabic)+" · "+dhikr.reference(arabic)+(note.isBlank()?"":"\n"+note),dhikr.quran());
        var counter=new Button();counter.getStyleClass().addAll("primary","adhkar-counter");counter.setId(dhikr.id());
        var origin=new Button(i18n.text("duaSourceShort"));origin.setOnAction(e->source.accept(dhikr));
        var row=new HBox(10,counter,origin);row.setAlignment(Pos.CENTER_LEFT);
        var card=new VBox(10,passage,row);card.getStyleClass().add("adhkar-card");
        card.setMinSize(0,0);passage.setMinSize(0,0);
        Runnable refresh=()->{
            boolean read=adhkar.isRead(dhikr);
            counter.setText(read?i18n.text("adhkarRead"):i18n.text("adhkarCount",adhkar.count(dhikr),dhikr.count()));
            counter.setDisable(read);card.getStyleClass().remove("read");if(read)card.getStyleClass().add("read");
        };
        counter.setOnAction(e->run(()->{adhkar.recite(dhikr);refresh.run();refreshProgress();if(adhkar.isRead(dhikr))controller.progressed();}));
        counters.add(refresh);refresh.run();return card;
    }
    private void refreshProgress(){progress.setText(i18n.text("adhkarProgress",adhkar.readCount(period),adhkar.entries(period).size()));}
    private void apply(boolean timed) {
        if(updating||from.getValue()==null||to.getValue()==null)return;
        var old=adhkar.settings();boolean morning=period==Adhkar.Period.MORNING;
        var next=morning?new Adhkar.Settings(timed,from.getValue(),to.getValue(),old.eveningStart(),old.eveningEnd())
                :new Adhkar.Settings(timed,old.morningStart(),old.morningEnd(),from.getValue(),to.getValue());
        if(!next.valid()) {
            problem.setText(i18n.text("adhkarInvalidTimes"));problem.setVisible(true);
            updating=true;from.setValue(old.start(period));to.setValue(old.end(period));updating=false;return;
        }
        run(()->{adhkar.settings(next);problem.setVisible(false);controller.changed();});
    }
    private void run(Runnable action) {
        try {action.run();} catch(RuntimeException e){problem.setText(i18n.text("duaSaveError"));problem.setVisible(true);}
    }
    private ComboBox<Integer> time(String label,String id) {
        var box=new ComboBox<Integer>();box.setId(id);box.setAccessibleText(i18n.text(label));box.setVisibleRowCount(12);
        IntStream.range(0,96).map(n->n*15).forEach(box.getItems()::add);
        box.setConverter(new StringConverter<>() {
            public String toString(Integer value){return value==null?"":String.format(java.util.Locale.ROOT,"%02d:%02d",value/60,value%60);}
            public Integer fromString(String value){return null;}
        });
        return box;
    }
    private HBox field(String key,ComboBox<Integer> box) {
        var label=new Label(i18n.text(key));label.setLabelFor(box);var row=new HBox(6,label,box);row.setAlignment(Pos.CENTER_LEFT);return row;
    }
}
