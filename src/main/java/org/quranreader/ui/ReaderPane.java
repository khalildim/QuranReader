package org.quranreader.ui;

import java.util.function.*;
import javafx.application.Platform;
import javafx.geometry.*;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import javafx.util.StringConverter;
import org.quranreader.SurahPlayer;
import org.quranreader.data.QuranText;

public final class ReaderPane extends BorderPane {
    public interface Actions {
        void download(); void previous(); void next();
        void reading(int surah,int ayah); void bookmark(int surah,int ayah); void markRead(int surah);
        void setting(String key,String value);
        void tafsir(int surah,int ayah);
    }
    private final I18n i18n;
    private final SurahPlayer player;
    private final Actions actions;
    private final ListView<QuranText.Verse> verses=new ListView<>();
    private final Label title=new Label(),subtitle=new Label(),status=new Label(),timing=new Label();
    private final Label elapsed=new Label(),total=new Label(),activeAyah=new Label();
    private final Slider seek=new Slider(0,1,0);
    private final Button play,pause,download,previousAyah,nextAyah;
    private final CheckBox follow;
    private final ComboBox<String> scope=new ComboBox<>(),repeat=new ComboBox<>();
    private QuranText.Surah surah;
    private boolean selecting,updatingSeek,syncingRepeat;
    private int selected=1;
    private double fontSize;

    public ReaderPane(I18n i18n,SurahPlayer player,Actions actions,double fontSize,boolean followAudio,double speed) {
        this.i18n=i18n;this.player=player;this.actions=actions;this.fontSize=fontSize;
        getStyleClass().add("reader-pane");setMinSize(0,0);
        title.getStyleClass().add("surah-heading");
        subtitle.getStyleClass().add("muted");subtitle.setWrapText(true);subtitle.setMinWidth(0);subtitle.setMaxWidth(Double.MAX_VALUE);
        var reciterTip=new Tooltip();reciterTip.textProperty().bind(subtitle.textProperty());subtitle.setTooltip(reciterTip);
        var mark=button("markRead",() -> {if(surah!=null)actions.markRead(surah.number());});
        var bookmark=button("bookmark",() -> {if(surah!=null)actions.bookmark(surah.number(),selected);});
        var tafsir=button("tafsir",() -> {if(surah!=null)actions.tafsir(surah.number(),selected);});
        tafsir.setId("open-tafsir");
        follow=new CheckBox(i18n.text("follow"));follow.setSelected(followAudio);
        follow.setOnAction(e -> actions.setting("follow",Boolean.toString(follow.isSelected())));
        FlowPane tools=new FlowPane(10,8,mark,bookmark,tafsir,follow);
        VBox readingDetails=new VBox(7,tools);
        Button more=new Button(i18n.text("readingOptions"));more.setId("reading-options");more.setMinWidth(Region.USE_PREF_SIZE);
        Region titleSpace=new Region();HBox.setHgrow(titleSpace,Priority.ALWAYS);
        HBox titleRow=new HBox(10,title,titleSpace,more);titleRow.setAlignment(Pos.CENTER_LEFT);
        VBox heading=new VBox(7,titleRow,subtitle,readingDetails);
        heading.setPadding(new Insets(16,24,12,24));
        setTop(heading);
        verses.setId("verse-list");verses.getStyleClass().add("verse-list");
        verses.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
        verses.setCellFactory(view -> new ListCell<>() {
            private final QuranVerseView row=new QuranVerseView();
            {
                prefWidthProperty().bind(verses.widthProperty().subtract(54));
                row.prefWidthProperty().bind(widthProperty().subtract(22));
                row.maxWidthProperty().bind(row.prefWidthProperty());
                setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            }
            @Override protected double computePrefHeight(double width) {
                if(isEmpty())return super.computePrefHeight(width);
                double available=(width>0?width:getWidth())-getInsets().getLeft()-getInsets().getRight();
                return row.prefHeight(Math.max(120,available))+getInsets().getTop()+getInsets().getBottom();
            }
            @Override protected void updateItem(QuranText.Verse value,boolean empty) {
                super.updateItem(value,empty);
                pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("reciting"),
                        !empty&&value!=null&&value.ayah()==player.ayahProperty().get());
                if(empty||value==null){setGraphic(null);setAccessibleText(null);return;}
                row.verse(value.ayah(),value.text(),ReaderPane.this.fontSize);
                setAccessibleText(i18n.text("ayah",value.ayah())+" "+value.text());
                setGraphic(row);
            }
        });
        verses.getSelectionModel().selectedItemProperty().addListener((o,old,value) -> {
            if(value==null||selecting)return;
            selected=value.ayah();actions.reading(value.surah(),selected);
            if("oneAyah".equals(scope.getValue()))applyRepeat();
        });
        verses.setOnMouseClicked(e -> {if(e.getClickCount()==2)jump(selected);});
        verses.setOnKeyPressed(e -> {
            if(e.getCode()==KeyCode.ENTER){jump(selected);e.consume();}
        });
        // Store the first visible ayah after a user scroll settles, without treating it as completed reading.
        var settled=new javafx.animation.PauseTransition(javafx.util.Duration.millis(350));
        settled.setOnFinished(e -> {
            var bounds=verses.localToScene(verses.getBoundsInLocal());
            verses.lookupAll(".list-cell").stream().filter(n -> n instanceof ListCell<?>)
                    .map(n -> (ListCell<?>)n).filter(c -> c.getItem() instanceof QuranText.Verse)
                    .filter(c -> c.localToScene(c.getBoundsInLocal()).getMaxY()>bounds.getMinY()+8
                            &&c.localToScene(c.getBoundsInLocal()).getMinY()<bounds.getMaxY()-8)
                    .min(java.util.Comparator.comparingDouble(c -> c.localToScene(c.getBoundsInLocal()).getMinY()))
                    .ifPresent(c -> {var verse=(QuranText.Verse)c.getItem();actions.reading(verse.surah(),verse.ayah());});
        });
        verses.addEventFilter(ScrollEvent.SCROLL,e -> settled.playFromStart());
        setCenter(verses);
        seek.setId("seek");seek.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
        seek.setAccessibleText(i18n.text("lastPosition",""));
        seek.setOnMouseReleased(e -> player.seek(seek.getValue()));
        seek.valueChangingProperty().addListener((o,old,value) -> {if(!value&&!updatingSeek)player.seek(seek.getValue());});
        seek.setOnKeyReleased(e -> {
            switch(e.getCode()){case LEFT,RIGHT,HOME,END,PAGE_UP,PAGE_DOWN -> player.seek(seek.getValue()); default -> {}}
        });
        Region spacer=new Region();HBox.setHgrow(spacer,Priority.ALWAYS);
        HBox time=new HBox(elapsed,spacer,total);time.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
        Button previous=button("previous",actions::previous),next=button("next",actions::next);
        play=button("play",player::play);play.getStyleClass().add("primary");play.setId("play");
        pause=button("pause",player::pause);pause.setId("pause");
        download=button("download",actions::download);download.setId("download-selected");
        previousAyah=button("previousAyah",() -> jump(Math.max(1,currentAyah()-1)));
        nextAyah=button("nextAyah",() -> {if(surah!=null)jump(Math.min(surah.verses().size(),currentAyah()+1));});
        FlowPane transport=new FlowPane(8,8,previous,previousAyah,play,pause,nextAyah,next,download);
        transport.setAlignment(Pos.CENTER);
        scope.getItems().addAll("wholeSurah","oneAyah");scope.setConverter(keys());scope.setValue("wholeSurah");
        repeat.getItems().addAll("once","twice","forever");repeat.setConverter(keys());repeat.setValue("once");
        scope.setAccessibleText(i18n.text("scope"));repeat.setAccessibleText(i18n.text("repeat"));
        scope.setOnAction(e -> applyRepeat());repeat.setOnAction(e -> applyRepeat());
        ComboBox<Double> rates=new ComboBox<>();
        rates.getItems().addAll(.5,.75,1d,1.25,1.5,2d);rates.setValue(speed);
        rates.setAccessibleText(i18n.text("speed"));
        rates.setConverter(new StringConverter<>() {
            public String toString(Double d){return d==null?"":d+"×";}
            public Double fromString(String s){return Double.parseDouble(s);}
        });
        rates.setOnAction(e -> {player.speed(rates.getValue());actions.setting("speed",rates.getValue().toString());});
        FlowPane options=new FlowPane(10,8,LayoutSupport.field(i18n.text("scope"),scope),
                LayoutSupport.field(i18n.text("repeat"),repeat),LayoutSupport.field(i18n.text("speed"),rates),activeAyah);
        options.setAlignment(Pos.CENTER);
        status.setWrapText(true);status.setAlignment(Pos.CENTER);status.getStyleClass().add("muted");
        timing.setWrapText(true);timing.getStyleClass().add("muted");timing.setAlignment(Pos.CENTER);
        VBox playbackDetails=new VBox(7,options,status,timing);
        VBox controls=new VBox(7,seek,time,transport,playbackDetails);
        controls.setAlignment(Pos.CENTER);controls.setPadding(new Insets(14,24,16,24));controls.getStyleClass().add("playback-panel");
        setBottom(controls);
        boolean[] dialogOpen={false};
        Runnable resize=()->{
            if(dialogOpen[0])return;
            boolean compact=getHeight()<620||getWidth()<800;
            subtitle.setWrapText(!compact);
            LayoutSupport.shown(readingDetails,!compact);LayoutSupport.shown(playbackDetails,!compact);
            LayoutSupport.shown(more,compact);
            for(var secondary:new Button[]{previous,next,download})LayoutSupport.shown(secondary,!compact);
            heading.setPadding(compact?new Insets(8,12,6,12):new Insets(16,24,12,24));
            controls.setPadding(compact?new Insets(6,12,8,12):new Insets(14,24,16,24));
            controls.setSpacing(compact?3:7);
        };
        more.setOnAction(e->{
            dialogOpen[0]=true;
            heading.getChildren().remove(readingDetails);controls.getChildren().remove(playbackDetails);
            LayoutSupport.shown(readingDetails,true);LayoutSupport.shown(playbackDetails,true);
            var dialogDownload=button("download",actions::download);dialogDownload.disableProperty().bind(download.disableProperty());
            var navigation=new FlowPane(8,8,button("previous",actions::previous),button("next",actions::next),dialogDownload);
            var details=new VBox(16,readingDetails,playbackDetails,navigation);
            try {LayoutSupport.dialog(this,i18n,i18n.text("readingOptions"),details);}
            finally {
                details.getChildren().clear();dialogDownload.disableProperty().unbind();
                heading.getChildren().add(readingDetails);controls.getChildren().add(playbackDetails);
                dialogOpen[0]=false;resize.run();
            }
        });
        widthProperty().addListener((o,old,value)->resize.run());heightProperty().addListener((o,old,value)->resize.run());
        resize.run();refresh();
    }
    private Button button(String key,Runnable action){var b=new Button(i18n.text(key));b.setOnAction(e -> action.run());return b;}
    private StringConverter<String> keys(){return new StringConverter<>(){public String toString(String k){return k==null?"":i18n.text(k);}public String fromString(String s){return s;}};}
    private int currentAyah(){return player.ayahProperty().get()>0?player.ayahProperty().get():selected;}
    private void jump(int number){
        if(player.timings().range(number).isEmpty())return;
        selectAyah(number);player.jumpToAyah(number);player.play();
    }
    private void applyRepeat(){
        if(syncingRepeat)return;
        var choice="oneAyah".equals(scope.getValue())?SurahPlayer.Scope.AYAH:SurahPlayer.Scope.SURAH;
        int count="forever".equals(repeat.getValue())?0:"twice".equals(repeat.getValue())?2:1;
        if(!player.repeat(choice,count,selected)){scope.setValue("wholeSurah");status.setText(i18n.text("notTimed"));}
    }
    public void show(QuranText.Surah value,String reciter,int readingAyah){
        surah=value;title.setText(value.number()+" · "+value.name(i18n.arabic()));
        subtitle.setText(reciter==null?i18n.text("hafs"):reciter+"  ·  "+i18n.text("hafs"));
        selecting=true;verses.getItems().setAll(value.verses());selecting=false;
        syncingRepeat=true;
        scope.setValue(player.scope()==SurahPlayer.Scope.AYAH?"oneAyah":"wholeSurah");
        repeat.setValue(player.repeatCount()==0?"forever":player.repeatCount()==2?"twice":"once");
        syncingRepeat=false;
        selectAyah(Math.min(Math.max(1,readingAyah),value.verses().size()));refresh();
    }
    public void selectAyah(int ayah){
        selected=ayah;selecting=true;verses.getSelectionModel().select(ayah-1);selecting=false;
        Platform.runLater(() -> verses.scrollTo(ayah-1));
    }
    public int selectedAyah(){return selected;}
    public void fontSize(double value){fontSize=value;verses.refresh();}
    public void highlight(){
        verses.refresh();
        if(follow.isSelected()&&player.ayahProperty().get()>0)verses.scrollTo(player.ayahProperty().get()-1);
        activeAyah.setText(player.ayahProperty().get()>0?i18n.text("ayah",player.ayahProperty().get()):"");
    }
    public void refresh(){
        var state=player.stateProperty().get();
        play.setDisable(state==SurahPlayer.State.EMPTY||state==SurahPlayer.State.LOADING||state==SurahPlayer.State.PLAYING);
        pause.setDisable(state!=SurahPlayer.State.PLAYING);
        seek.setDisable(player.durationProperty().get()<=0||state==SurahPlayer.State.ERROR);
        seek.setMax(Math.max(1,player.durationProperty().get()));
        if(!seek.isValueChanging()&&!seek.isPressed()){updatingSeek=true;seek.setValue(player.durationProperty().get()>0?player.positionProperty().get():0);updatingSeek=false;}
        elapsed.setText(formatTime(player.positionProperty().get()));total.setText(player.durationProperty().get()>0?formatTime(player.durationProperty().get()):"—");
        status.setText(i18n.text("state."+state));
        status.setTooltip(state==SurahPlayer.State.ERROR?new Tooltip(player.errorProperty().get()):null);
        boolean timed=!player.timings().entries().isEmpty();
        previousAyah.setDisable(!timed);nextAyah.setDisable(!timed);
        timing.setText(timed?i18n.text("timingNote"):state==SurahPlayer.State.EMPTY?i18n.text("downloadToPlay"):i18n.text("untimed"));
    }
    public void setDownloadAvailable(boolean available){download.setDisable(!available);}
    public static String formatTime(double seconds){
        if(!Double.isFinite(seconds)||seconds<0)return "0:00";
        long n=(long)seconds;return n>=3600?"%d:%02d:%02d".formatted(n/3600,n/60%60,n%60):"%d:%02d".formatted(n/60,n%60);
    }
}
