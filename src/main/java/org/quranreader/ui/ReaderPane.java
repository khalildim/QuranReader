package org.quranreader.ui;

import java.util.*;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.geometry.*;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import javafx.util.Duration;
import javafx.util.StringConverter;
import org.quranreader.SurahPlayer;
import org.quranreader.data.QuranText;
import org.quranreader.model.Download;

public final class ReaderPane extends BorderPane implements ReaderView {
    public interface Actions {
        void download(); void previous(); void next();
        void reading(int surah,int ayah); void bookmark(int surah,int ayah); void markRead(int surah);
        void setting(String key,String value);
        void tafsir(int surah,int ayah);
        default Set<Integer> bookmarks(int surah){return Set.of();}
        default void notice(String key){}
        default void zoom(int direction){}
    }
    private static final PseudoClass RECITING=PseudoClass.getPseudoClass("reciting");
    private final I18n i18n;
    private final SurahPlayer player;
    private final Actions actions;
    private final ListView<QuranText.Verse> verses=new ListView<>();
    // Weak, because the list skin may discard and recreate its reusable cells.
    private final Set<VerseCell> cells=Collections.newSetFromMap(new WeakHashMap<>());
    private final Label title=new Label(),subtitle=new Label(),status=new Label(),timing=new Label();
    private final Label elapsed=new Label(),total=new Label();
    private final Slider seek=new Slider(0,1,0);
    private final StackPane playIcon=Icons.of("play");
    private final Button play=new Button(null,playIcon),previousAyah,nextAyah;
    private final CheckBox follow;
    private final ComboBox<String> scope=new ComboBox<>(),repeat=new ComboBox<>();
    private QuranText.Surah surah;
    private Set<Integer> bookmarks=Set.of();
    private Download download;
    private boolean selecting,updatingSeek,syncingRepeat,downloadAvailable;
    private int selected=1,reciting;
    private int anchoredAyah=1;
    private long revealGeneration,anchoredGeneration=-1;
    private double fontSize;
    private QuranFont fontFace=QuranFont.DEFAULT;

    public ReaderPane(I18n i18n,SurahPlayer player,Actions actions,double fontSize,boolean followAudio,double speed) {
        this.i18n=i18n;this.player=player;this.actions=actions;this.fontSize=fontSize;
        reciting=player.ayahProperty().get();getStyleClass().add("reader-pane");setMinSize(0,0);
        title.getStyleClass().add("surah-heading");
        subtitle.getStyleClass().add("muted");subtitle.setMinWidth(0);
        var reciterTip=new Tooltip();reciterTip.textProperty().bind(subtitle.textProperty());subtitle.setTooltip(reciterTip);
        var mark=button("markRead",() -> {if(surah!=null)actions.markRead(surah.number());});
        var tafsir=button("tafsir",() -> {if(surah!=null)actions.tafsir(surah.number(),selected);});
        tafsir.setId("open-tafsir");
        follow=new CheckBox(i18n.text("follow"));follow.setSelected(followAudio);
        follow.setOnAction(e -> actions.setting("follow",Boolean.toString(follow.isSelected())));
        HBox readingDetails=new HBox(10,mark,tafsir,follow);readingDetails.setAlignment(Pos.CENTER_LEFT);
        for(var control:new Region[]{mark,tafsir,follow})control.setMinWidth(Region.USE_PREF_SIZE);
        Button more=new Button(i18n.text("readingOptions"));more.setId("reading-options");more.setMinWidth(Region.USE_PREF_SIZE);
        VBox titles=new VBox(2,title,subtitle);titles.setMinWidth(0);HBox.setHgrow(titles,Priority.ALWAYS);
        HBox heading=new HBox(10,titles,readingDetails,more);heading.setAlignment(Pos.CENTER_LEFT);
        setTop(heading);
        verses.setId("verse-list");verses.getStyleClass().add("verse-list");
        verses.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
        verses.setCellFactory(view -> {var cell=new VerseCell(new QuranVerseView());cells.add(cell);return cell;});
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
        var settled=new PauseTransition(Duration.millis(350));
        settled.setOnFinished(e -> {
            var bounds=verses.localToScene(verses.getBoundsInLocal());
            verses.lookupAll(".list-cell").stream().filter(n -> n instanceof ListCell<?>)
                    .map(n -> (ListCell<?>)n).filter(c -> c.getItem() instanceof QuranText.Verse)
                    .filter(c -> c.localToScene(c.getBoundsInLocal()).getMaxY()>bounds.getMinY()+8
                            &&c.localToScene(c.getBoundsInLocal()).getMinY()<bounds.getMaxY()-8)
                    .min(Comparator.comparingDouble(c -> c.localToScene(c.getBoundsInLocal()).getMinY()))
                    .ifPresent(c -> {var verse=(QuranText.Verse)c.getItem();actions.reading(verse.surah(),verse.ayah());});
        });
        verses.addEventFilter(ScrollEvent.SCROLL,e -> {
            if(e.isShortcutDown()){if(e.getDeltaY()!=0)actions.zoom(e.getDeltaY()>0?1:-1);e.consume();return;}
            revealGeneration++;settled.playFromStart();
        });
        // Any deliberate interaction wins over a pending automatic scroll.
        verses.addEventFilter(MouseEvent.MOUSE_PRESSED,e -> revealGeneration++);
        verses.widthProperty().addListener((o,old,value) -> layoutChanged());
        verses.heightProperty().addListener((o,old,value) -> layoutChanged());
        setCenter(verses);
        seek.setId("seek");seek.setMinWidth(0);HBox.setHgrow(seek,Priority.ALWAYS);
        seek.setAccessibleText(i18n.text("lastPosition",""));
        seek.setOnMouseReleased(e -> player.seek(seek.getValue()));
        seek.valueChangingProperty().addListener((o,old,value) -> {if(!value&&!updatingSeek)player.seek(seek.getValue());});
        seek.setOnKeyReleased(e -> {
            switch(e.getCode()){case LEFT,RIGHT,HOME,END,PAGE_UP,PAGE_DOWN -> player.seek(seek.getValue()); default -> {}}
        });
        elapsed.setMinWidth(Region.USE_PREF_SIZE);total.setMinWidth(Region.USE_PREF_SIZE);
        HBox time=new HBox(10,elapsed,seek,total);time.setAlignment(Pos.CENTER);time.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
        play.setId("play");play.getStyleClass().add("primary");play.setMinWidth(Region.USE_PREF_SIZE);play.setOnAction(e -> primary());
        previousAyah=Icons.button("previousAyah",i18n.text("previousAyah"),() -> jump(Math.max(1,currentAyah()-1)));
        nextAyah=Icons.button("nextAyah",i18n.text("nextAyah"),() -> {if(surah!=null)jump(Math.min(surah.verses().size(),currentAyah()+1));});
        HBox transport=new HBox(6,Icons.button("previous",i18n.text("previous"),actions::previous),previousAyah,play,
                nextAyah,Icons.button("next",i18n.text("next"),actions::next));
        // Same direction as the seek bar in both languages.
        transport.setAlignment(Pos.CENTER);transport.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);transport.setMinWidth(Region.USE_PREF_SIZE);
        scope.getItems().addAll("wholeSurah","oneAyah");scope.setConverter(keys());scope.setValue("wholeSurah");
        repeat.getItems().addAll("once","twice","forever");repeat.setConverter(keys());repeat.setValue("once");
        scope.setOnAction(e -> applyRepeat());repeat.setOnAction(e -> applyRepeat());
        ComboBox<Double> rates=new ComboBox<>();
        rates.getItems().addAll(.5,.75,1d,1.25,1.5,2d);rates.setValue(speed);
        rates.setConverter(new StringConverter<>() {
            public String toString(Double d){return d==null?"":d+"×";}
            public Double fromString(String s){return Double.parseDouble(s);}
        });
        rates.setOnAction(e -> {player.speed(rates.getValue());actions.setting("speed",rates.getValue().toString());});
        for(var control:List.of(scope,repeat,rates))control.setMinWidth(Region.USE_PREF_SIZE);
        describe(scope,"scope");describe(repeat,"repeat");describe(rates,"speed");
        HBox options=new HBox(8,scope,repeat,rates);options.setAlignment(Pos.CENTER_RIGHT);
        status.setMinWidth(0);status.setId("playback-status");
        timing.setMinWidth(0);timing.getStyleClass().add("muted");
        var timingTip=new Tooltip();timingTip.textProperty().bind(timing.textProperty());timing.setTooltip(timingTip);
        VBox state=new VBox(1,status,timing);state.setAlignment(Pos.CENTER_LEFT);state.setMinWidth(0);state.setPrefWidth(330);
        HBox.setHgrow(state,Priority.ALWAYS);
        HBox optionsHolder=new HBox(options);optionsHolder.setAlignment(Pos.CENTER_RIGHT);
        optionsHolder.setMinWidth(Region.USE_PREF_SIZE);HBox.setHgrow(optionsHolder,Priority.ALWAYS);
        HBox playback=new HBox(12,state,transport,optionsHolder);playback.setAlignment(Pos.CENTER);
        VBox controls=new VBox(6,time,playback);controls.getStyleClass().add("playback-panel");
        setBottom(controls);
        boolean[] dialogOpen={false};
        Runnable resize=()->{
            if(dialogOpen[0])return;
            boolean compact=getHeight()<520||getWidth()<960;
            LayoutSupport.shown(readingDetails,!compact);LayoutSupport.shown(optionsHolder,!compact);
            LayoutSupport.shown(more,compact);
            heading.setPadding(compact?new Insets(6,12,6,12):new Insets(12,24,10,24));
            controls.setPadding(compact?new Insets(6,12,8,12):new Insets(10,24,12,24));
        };
        more.setOnAction(e->{
            dialogOpen[0]=true;
            heading.getChildren().remove(readingDetails);optionsHolder.getChildren().remove(options);
            LayoutSupport.shown(readingDetails,true);
            var labels=new HBox(16);
            for(var control:List.of(scope,repeat,rates)) {
                options.getChildren().remove(control);labels.getChildren().add(LayoutSupport.field(control.getAccessibleText(),control));
            }
            var details=new VBox(18,readingDetails,labels);
            try {LayoutSupport.dialog(this,i18n,i18n.text("readingOptions"),details,230);}
            finally {
                labels.getChildren().forEach(field->((VBox)field).getChildren().clear());details.getChildren().clear();
                options.getChildren().setAll(scope,repeat,rates);optionsHolder.getChildren().add(options);
                heading.getChildren().add(1,readingDetails);
                dialogOpen[0]=false;resize.run();
            }
        });
        widthProperty().addListener((o,old,value)->resize.run());heightProperty().addListener((o,old,value)->resize.run());
        resize.run();refresh();
    }
    private final class VerseCell extends WrappedCell<QuranText.Verse> {
        private final QuranVerseView row;
        private final StackPane bookmarkIcon;
        private final Button bookmark;
        VerseCell(QuranVerseView row) {
            super(verses,row,54);this.row=row;
            var play=Icons.button("play",i18n.text("playAyah"),() -> {choose();jump(getItem().ayah());});
            var tafsir=Icons.button("read",i18n.text("tafsirShort"),() -> {choose();actions.tafsir(getItem().surah(),getItem().ayah());});
            bookmark=Icons.button("bookmark",i18n.text("bookmarkAdd"),() -> {choose();toggleBookmark();});
            bookmarkIcon=(StackPane)bookmark.getGraphic();
            row.actions(play,tafsir,bookmark);
        }
        private void choose(){verses.getSelectionModel().select(getItem());}
        /** Very long lines are tiring to follow, so wide windows keep a centred column. */
        @Override protected double contentWidth(double available){return Math.min(available,fontSize*32);}
        @Override protected void show(QuranText.Verse value) {
            row.verse(value.ayah(),value.text(),fontSize,fontFace);
            setAccessibleText(i18n.text("ayah",value.ayah())+" "+value.text());
        }
        @Override protected void updateItem(QuranText.Verse value,boolean empty){super.updateItem(value,empty);mark();}
        void mark() {
            var value=getItem();boolean present=!isEmpty()&&value!=null;
            pseudoClassStateChanged(RECITING,present&&value.ayah()==reciting);
            boolean marked=present&&bookmarks.contains(value.ayah());
            Icons.set(bookmarkIcon,marked?"bookmarked":"bookmark");
            Icons.label(bookmark,i18n.text(marked?"bookmarkRemove":"bookmarkAdd"));
            bookmark.getStyleClass().remove("marked");if(marked)bookmark.getStyleClass().add("marked");
        }
    }
    private void describe(ComboBox<?> control,String key){
        control.setAccessibleText(i18n.text(key));control.setTooltip(new Tooltip(i18n.text(key)));
    }
    private Button button(String key,Runnable action){var b=new Button(i18n.text(key));b.setOnAction(e -> action.run());return b;}
    private StringConverter<String> keys(){return new StringConverter<>(){public String toString(String k){return k==null?"":i18n.text(k);}public String fromString(String s){return s;}};}
    private int currentAyah(){return player.ayahProperty().get()>0?player.ayahProperty().get():selected;}
    private void jump(int number){
        if(player.range(number).isEmpty()){
            actions.notice(player.stateProperty().get()==SurahPlayer.State.EMPTY?"downloadToPlay":"untimed");return;
        }
        selectAyah(number);player.jumpToAyah(number);player.play();
    }
    /** One button always offers the next useful step: download, play or pause. */
    private void primary(){
        if(needsDownload())actions.download();else togglePlayback();
    }
    public void togglePlayback(){
        if(player.stateProperty().get()==SurahPlayer.State.PLAYING)player.pause();else player.play();
    }
    public void toggleBookmark(){
        if(surah==null)return;
        actions.bookmark(surah.number(),selected);refreshBookmarks();
    }
    public void refreshBookmarks(){
        if(surah==null)return;
        bookmarks=actions.bookmarks(surah.number());cells.forEach(VerseCell::mark);
    }
    private void applyRepeat(){
        if(syncingRepeat)return;
        var choice="oneAyah".equals(scope.getValue())?SurahPlayer.Scope.AYAH:SurahPlayer.Scope.SURAH;
        int count="forever".equals(repeat.getValue())?0:"twice".equals(repeat.getValue())?2:1;
        if(!player.repeat(choice,count,selected)){scope.setValue("wholeSurah");actions.notice("notTimed");}
    }
    public void show(QuranText.Surah value,String reciter,int readingAyah){
        surah=value;SurahHeading.show(title,value,i18n);
        subtitle.setText(reciter==null?i18n.text("hafs"):reciter+"  ·  "+i18n.text("hafs"));
        bookmarks=actions.bookmarks(value.number());
        selecting=true;verses.getItems().setAll(value.verses());selecting=false;
        syncingRepeat=true;
        scope.setValue(player.scope()==SurahPlayer.Scope.AYAH?"oneAyah":"wholeSurah");
        repeat.setValue(player.repeatCount()==0?"forever":player.repeatCount()==2?"twice":"once");
        syncingRepeat=false;
        selectAyah(Math.min(Math.max(1,readingAyah),value.verses().size()));refresh();
    }
    public void selectAyah(int ayah){
        selected=ayah;selecting=true;verses.getSelectionModel().select(ayah-1);selecting=false;
        keepVisible(ayah);
    }
    private void keepVisible(int ayah){
        if(ayah>1&&verses.getHeight()<=0){
            // A new page would briefly show the first ayah; wait for the saved one, but never for long.
            verses.setOpacity(0);
            var limit=new PauseTransition(Duration.millis(1500));limit.setOnFinished(e -> verses.setOpacity(1));limit.play();
        }
        long generation=++revealGeneration;anchoredGeneration=generation;anchoredAyah=ayah;
        Platform.runLater(() -> reveal(ayah,generation,0,0));
    }
    /** Until the user moves, resizing or changing the text size keeps the same ayah in view. */
    private void layoutChanged(){if(anchoredGeneration==revealGeneration)keepVisible(anchoredAyah);}
    /**
     * Rows have very different heights and are only measured once laid out, so a single early
     * scroll can land on another ayah. Repeat until the ayah has stayed in view, unless the user moves.
     */
    private void reveal(int ayah,long generation,int attempt,int settled){
        if(generation!=revealGeneration||attempt>=60||settled>=3)return;
        if(verses.getScene()!=null&&verses.getHeight()>0&&verses.getSkin()!=null) {
            // Each pass measures the rows it reveals, which corrects the next one. Doing this at once
            // avoids showing the wrong ayah while waiting for later frames.
            for(int pass=0;pass<4;pass++){verses.scrollTo(ayah-1);verses.applyCss();verses.layout();}
        }
        int visible=startsInView(ayah)?settled+1:0;
        if(visible>0)verses.setOpacity(1);
        var wait=new PauseTransition(Duration.millis(60));
        wait.setOnFinished(e -> reveal(ayah,generation,attempt+1,visible));wait.play();
    }
    private boolean startsInView(int ayah){
        var view=verses.localToScene(verses.getBoundsInLocal());
        return cells.stream().anyMatch(cell -> {
            if(cell.isEmpty()||cell.getItem()==null||cell.getItem().ayah()!=ayah||!cell.isVisible()||cell.getScene()==null)return false;
            double top=cell.localToScene(cell.getBoundsInLocal()).getMinY();
            return top>=view.getMinY()-2&&top<view.getMaxY()-20;
        });
    }
    public void focusText(){verses.requestFocus();}
    public int selectedAyah(){return selected;}
    public void fontSize(double value){if(value==fontSize)return;fontSize=value;verses.refresh();layoutChanged();}
    @Override public void fontFace(QuranFont value){if(value==fontFace)return;fontFace=value;verses.refresh();layoutChanged();}
    public void highlight(){
        reciting=player.ayahProperty().get();cells.forEach(VerseCell::mark);
        if(follow.isSelected()&&reciting>0){revealGeneration++;verses.scrollTo(reciting-1);}
        refresh();
    }
    private boolean needsDownload(){
        return player.stateProperty().get()==SurahPlayer.State.EMPTY&&(download==null||!download.ready());
    }
    private boolean downloading(){
        return download!=null&&Set.of("queued","downloading","verifying").contains(download.status());
    }
    public void refresh(){
        var state=player.stateProperty().get();
        String key;boolean disabled;
        if(needsDownload()){
            key=download==null?"download":downloading()?download.status():"paused".equals(download.status())?"resume":"retry";
            disabled=downloading()||download==null&&!downloadAvailable;
        }else{
            key=state==SurahPlayer.State.PLAYING?"pause":"play";
            disabled=state==SurahPlayer.State.EMPTY||state==SurahPlayer.State.LOADING;
        }
        play.setText(i18n.text(key));play.setDisable(disabled);
        Icons.set(playIcon,needsDownload()?"library":key);
        seek.setDisable(player.durationProperty().get()<=0||state==SurahPlayer.State.ERROR);
        seek.setMax(Math.max(1,player.durationProperty().get()));
        if(!seek.isValueChanging()&&!seek.isPressed()){updatingSeek=true;seek.setValue(player.durationProperty().get()>0?player.positionProperty().get():0);updatingSeek=false;}
        elapsed.setText(formatTime(player.positionProperty().get()));total.setText(player.durationProperty().get()>0?formatTime(player.durationProperty().get()):"—");
        String active=reciting>0?" · "+i18n.text("ayah",reciting):"";
        status.setText(i18n.text("state."+state)+active);
        status.setTooltip(state==SurahPlayer.State.ERROR?new Tooltip(status.getText()+"\n"+player.errorProperty().get()):null);
        boolean timed=!player.timings().entries().isEmpty();
        previousAyah.setDisable(!timed);nextAyah.setDisable(!timed);
        if(needsDownload()&&downloading())
            timing.setText(i18n.text(download.status())+(download.progress()>=0?" · "+(int)(download.progress()*100)+"%":""));
        else timing.setText(timed?i18n.text("timingNote"):state==SurahPlayer.State.EMPTY?i18n.text("downloadToPlay"):i18n.text("untimed"));
    }
    /** Reflects whether the current surah can be, is being, or has been downloaded. */
    public void download(boolean available,Download current){downloadAvailable=available;download=current;refresh();}
    public static String formatTime(double seconds){
        if(!Double.isFinite(seconds)||seconds<0)return "0:00";
        long n=(long)seconds;return n>=3600?"%d:%02d:%02d".formatted(n/3600,n/60%60,n%60):"%d:%02d".formatted(n/60,n%60);
    }
}
