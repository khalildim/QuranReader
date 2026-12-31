package org.quranreader.ui;

import java.util.*;
import java.util.function.Consumer;
import javafx.geometry.*;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.TextAlignment;
import javafx.util.StringConverter;
import org.quranreader.SurahPlayer;
import org.quranreader.data.*;
import org.quranreader.model.Download;

/** The reading page of the mushaf design: Quran on one page, tafsir on the facing one, and the player bar below every page. */
public final class MushafReader implements ReaderView {
    private final I18n i18n;
    private final SurahPlayer player;
    private final ReaderPane.Actions actions;
    private final TafsirText tafsir;
    private final MushafPage text;
    private final Page page;
    private final VBox bar=new VBox(4);
    private final Label title=new Label(),now=new Label(),status=new Label(),elapsed=new Label(),total=new Label();
    private final Label ayahTitle=Spread.heading(""),explanation=arabic("tafsir-text"),footnotes=arabic("tafsir-footnotes");
    private final SVGPath ribbon=new SVGPath();
    private final Button bookmark=new Button(),play=new Button();
    private final AyahTrack track;
    private final CheckBox follow;
    private final ComboBox<String> scope=new ComboBox<>(),repeat=new ComboBox<>();
    private QuranText.Surah surah;
    private Set<Integer> bookmarks=Set.of();
    private Download download;
    private boolean downloadAvailable,syncingRepeat;
    private int selected=1,reciting;
    private ScrollPane commentary;

    private static final class Page extends Spread {
        Page(I18n i18n){super(i18n.text("read"),i18n.text("tafsirPage"),.575);}
    }
    /** The reciter control is supplied by the application, which also keeps its name current. */
    public MushafReader(I18n i18n,SurahPlayer player,ReaderPane.Actions actions,TafsirText tafsir,Consumer<String> openLink,
                        Node reciter,double fontSize,boolean followAudio,double speed) {
        this.i18n=i18n;this.player=player;this.actions=actions;this.tafsir=tafsir;
        reciting=player.ayahProperty().get();
        text=new MushafPage(i18n,fontSize,new MushafPage.Actions(){
            public void select(int ayah){chosen(ayah);}
            public void play(int ayah){playAyah(ayah);}
            public void reached(int ayah){if(surah!=null)actions.reading(surah.number(),ayah);}
            public void zoom(int direction){actions.zoom(direction);}
        });
        page=new Page(i18n);
        title.getStyleClass().add("plate-title");title.setId("surah-title");
        var edition=new Label(i18n.text("hafs"));edition.setMinWidth(0);
        var plate=new HBox(16,title,space(),edition);plate.getStyleClass().add("plate");plate.setAlignment(Pos.CENTER_LEFT);plate.setMinHeight(Region.USE_PREF_SIZE);
        title.setMinWidth(Region.USE_PREF_SIZE);
        VBox.setVgrow(text,Priority.ALWAYS);page.first.getChildren().addAll(plate,text);page.first.setSpacing(6);
        commentaryPage(openLink);
        follow=new CheckBox(i18n.text("follow"));follow.setId("follow");follow.setSelected(followAudio);
        follow.setOnAction(e->{actions.setting("follow",Boolean.toString(follow.isSelected()));if(follow.isSelected())highlight();});
        track=new AyahTrack(i18n.text("ayahTrack"),n->i18n.text(continuous()?"seekPosition":"ayah",n),this::seek,this::step);track.setId("ayah-track");
        playerBar(reciter,speed);refresh();
    }
    public Node page(){return page;}
    public Node bar(){return bar;}

    private void commentaryPage(Consumer<String> openLink) {
        ayahTitle.setId("ayah-title");
        ribbon.setContent("M0 0h24v62L12 51 0 62z");ribbon.getStyleClass().add("ribbon");ribbon.setVisible(false);
        ribbon.managedProperty().bind(ribbon.visibleProperty());
        var heading=new HBox(12,ayahTitle,space(),ribbon);heading.setAlignment(Pos.TOP_LEFT);heading.setMinHeight(Region.USE_PREF_SIZE);
        var playThis=new Button(i18n.text("playAyahShort"));playThis.setId("play-ayah");playThis.setOnAction(e->playAyah(selected));
        bookmark.setId("bookmark");bookmark.setOnAction(e->toggleBookmark());
        var tools=new FlowPane(8,8,playThis,bookmark);tools.getStyleClass().add("ruled-below");tools.setMinHeight(Region.USE_PREF_SIZE);
        var name=new Label(i18n.text("tafsirTitle"));name.getStyleClass().add("page-label");name.setWrapText(true);
        var notesName=new Label(i18n.text("tafsirFootnotes"));notesName.getStyleClass().add("page-label");
        notesName.visibleProperty().bind(footnotes.visibleProperty());notesName.managedProperty().bind(footnotes.visibleProperty());
        footnotes.managedProperty().bind(footnotes.visibleProperty());
        var credit=new Label(i18n.text("tafsirAttribution",TafsirText.VERSION));credit.setWrapText(true);credit.getStyleClass().add("muted");
        var source=new Hyperlink(i18n.text("tafsirSource"));source.setWrapText(true);
        source.setOnAction(e->{if(surah!=null)openLink.accept(TafsirText.sourceUrl(surah.number(),selected));});
        var terms=new Hyperlink(i18n.text("tafsirTerms"));terms.setWrapText(true);terms.setOnAction(e->openLink.accept(TafsirText.TERMS));
        var content=new VBox(10,name,explanation,notesName,footnotes,credit,new FlowPane(10,2,source,terms));
        content.setPadding(new Insets(12,12,20,2));
        commentary=Spread.scroll(content);commentary.setId("tafsir-scroll");
        if(tafsir==null)content.getChildren().setAll(message("tafsirUnavailable"));
        var read=new Button(i18n.text("markRead"));read.setId("mark-read");
        read.setOnAction(e->{if(surah!=null)actions.markRead(surah.number());});
        var smaller=new Button(i18n.text("letter")+"−");Icons.label(smaller,i18n.text("textSmaller"));smaller.setOnAction(e->actions.zoom(-1));
        var larger=new Button(i18n.text("letter")+"+");Icons.label(larger,i18n.text("textLarger"));larger.setOnAction(e->actions.zoom(1));
        smaller.setId("text-smaller");larger.setId("text-larger");
        for(var button:new Button[]{read,smaller,larger})button.setMinWidth(Region.USE_PREF_SIZE);
        var footer=new HBox(6,read,space(),smaller,larger);footer.setAlignment(Pos.CENTER_LEFT);footer.getStyleClass().add("ruled-above");footer.setMinHeight(Region.USE_PREF_SIZE);
        page.second.getChildren().addAll(heading,tools,commentary,footer);
    }
    private void playerBar(Node reciter,double speed) {
        bar.getStyleClass().add("player-bar");bar.setId("player-bar");
        elapsed.setMinWidth(46);total.setMinWidth(46);total.setAlignment(Pos.CENTER_RIGHT);
        HBox.setHgrow(track,Priority.ALWAYS);
        var time=new HBox(10,elapsed,track,total);time.setAlignment(Pos.CENTER);time.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
        now.getStyleClass().add("now-title");now.setId("now-title");now.setMinWidth(0);
        status.setId("playback-status");status.setMinWidth(0);
        status.managedProperty().bind(status.textProperty().isNotEmpty());
        var tip=new Tooltip();tip.textProperty().bind(status.textProperty());status.setTooltip(tip);
        var details=new HBox(10,reciter,status);details.setAlignment(Pos.CENTER_LEFT);details.setMinWidth(0);
        var current=new VBox(0,now,details);current.setAlignment(Pos.CENTER_LEFT);current.setMinWidth(0);current.setPrefWidth(320);HBox.setHgrow(current,Priority.ALWAYS);
        play.setId("play");play.getStyleClass().add("gold");play.setMinWidth(Region.USE_PREF_SIZE);play.setPrefWidth(148);play.setOnAction(e->primary());
        play.setNodeOrientation(i18n.arabic()?NodeOrientation.RIGHT_TO_LEFT:NodeOrientation.LEFT_TO_RIGHT);
        var transport=new HBox(4,Icons.button("previous",i18n.text("previous"),actions::previous),
                Icons.button("previousAyah",i18n.text("previousAyah"),()->step(-1)),play,
                Icons.button("nextAyah",i18n.text("nextAyah"),()->step(1)),Icons.button("next",i18n.text("next"),actions::next));
        transport.setAlignment(Pos.CENTER);transport.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);transport.setMinWidth(Region.USE_PREF_SIZE);
        scope.getItems().addAll("wholeSurah","oneAyah");scope.setConverter(keys());scope.setValue("wholeSurah");
        repeat.getItems().addAll("once","twice","forever");repeat.setConverter(keys());repeat.setValue("once");
        scope.setOnAction(e->applyRepeat());repeat.setOnAction(e->applyRepeat());
        var rates=new ComboBox<Double>();rates.getItems().addAll(.5,.75,1d,1.25,1.5,2d);rates.setValue(speed);
        rates.setConverter(new StringConverter<>() {
            public String toString(Double d){return d==null?"":d+"×";}
            public Double fromString(String s){return Double.parseDouble(s);}
        });
        rates.setOnAction(e->{player.speed(rates.getValue());actions.setting("speed",rates.getValue().toString());});
        describe(scope,"scope");describe(repeat,"repeat");describe(rates,"speed");follow.setMinWidth(Region.USE_PREF_SIZE);
        var options=new HBox(8,follow,scope,repeat,rates);options.setAlignment(Pos.CENTER_RIGHT);options.setMinWidth(Region.USE_PREF_SIZE);
        var more=new ToggleButton(i18n.text("readingOptions"));more.setId("reading-options");more.setMinWidth(Region.USE_PREF_SIZE);
        var end=new HBox(more,options);end.setAlignment(Pos.CENTER_RIGHT);end.setMinWidth(Region.USE_PREF_SIZE);HBox.setHgrow(end,Priority.ALWAYS);
        var row=new HBox(16,current,transport,end);row.setAlignment(Pos.CENTER);
        bar.getChildren().addAll(time,row);
        // A narrow window has no room beside the buttons, so the options open on a line of their own.
        Runnable arrange=()->{
            boolean compact=bar.getWidth()<1160;LayoutSupport.shown(more,compact);
            var parent=compact?bar:end;
            if(options.getParent()!=parent){((Pane)options.getParent()).getChildren().remove(options);parent.getChildren().add(options);}
            LayoutSupport.shown(options,!compact||more.isSelected());
        };
        more.setOnAction(e->arrange.run());bar.widthProperty().addListener((o,old,value)->arrange.run());arrange.run();
    }
    private static Region space(){var space=new Region();HBox.setHgrow(space,Priority.ALWAYS);return space;}
    private static Label arabic(String id) {
        var label=new Label();label.setId(id);label.getStyleClass().add("commentary");label.setWrapText(true);label.setMinWidth(0);label.setMaxWidth(Double.MAX_VALUE);
        // Unmirrored geometry keeps Arabic on the right in both interface languages.
        label.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);label.setAlignment(Pos.TOP_RIGHT);label.setTextAlignment(TextAlignment.RIGHT);
        return label;
    }
    private Label message(String key){var label=new Label(i18n.text(key));label.setWrapText(true);return label;}
    private void describe(ComboBox<?> control,String key) {
        control.setAccessibleText(i18n.text(key));control.setTooltip(new Tooltip(i18n.text(key)));control.setMinWidth(Region.USE_PREF_SIZE);
    }
    private StringConverter<String> keys(){return new StringConverter<>(){public String toString(String k){return k==null?"":i18n.text(k);}public String fromString(String s){return s;}};}

    private boolean timed(){return !player.timings().entries().isEmpty();}
    /** Audio without ayah timings can only be searched as one piece. */
    private boolean continuous(){return player.stateProperty().get()!=SurahPlayer.State.EMPTY&&!timed();}
    private void chosen(int ayah) {
        selected=ayah;actions.reading(surah.number(),ayah);showAyah();
        if("oneAyah".equals(scope.getValue()))applyRepeat();
        refresh();
    }
    private void showAyah() {
        if(surah==null)return;
        ayahTitle.setText(i18n.text("ayah",selected));
        boolean marked=bookmarks.contains(selected);ribbon.setVisible(marked);
        bookmark.setText(i18n.text(marked?"bookmarkRemoveShort":"bookmarkAddShort"));
        if(tafsir==null)return;
        var entry=tafsir.entry(surah.number(),selected);
        explanation.setText(entry.text());footnotes.setText(entry.footnotes());footnotes.setVisible(!entry.footnotes().isBlank());
        commentary.setVvalue(0);
    }
    private void playAyah(int ayah) {
        if(surah==null)return;
        if(player.range(ayah).isEmpty()) {
            actions.notice(player.stateProperty().get()==SurahPlayer.State.EMPTY?"downloadToPlay":"untimed");return;
        }
        selectAyah(ayah);player.jumpToAyah(ayah);player.play();
    }
    /** Moves through the text, taking the recitation along when it follows ayahs. */
    private void step(int direction) {
        if(surah==null)return;
        if(continuous()) {
            player.seek(Math.clamp(player.positionProperty().get()+direction*5,0,
                    Math.max(0,player.durationProperty().get())));return;
        }
        int from=player.ayahProperty().get()>0?player.ayahProperty().get():selected;
        int ayah=Math.clamp(from+direction,1,surah.verses().size());
        selectAyah(ayah);actions.reading(surah.number(),ayah);player.jumpToAyah(ayah);
    }
    private void seek(int segment,double fraction) {
        if(surah==null)return;
        if(continuous()){player.seek(fraction*player.durationProperty().get());return;}
        selectAyah(segment);actions.reading(surah.number(),segment);
        player.range(segment).ifPresent(range->{
            if(player.scope()==SurahPlayer.Scope.AYAH)player.jumpToAyah(segment);
            else player.seek((range.startMs()+fraction*(range.endMs()-range.startMs()))/1000d);
        });
    }
    /** One button always offers the next useful step: download, play or pause. */
    private void primary(){if(needsDownload())actions.download();else togglePlayback();}
    @Override public void togglePlayback() {
        if(player.stateProperty().get()==SurahPlayer.State.PLAYING)player.pause();else player.play();
    }
    @Override public void toggleBookmark() {
        if(surah==null)return;
        actions.bookmark(surah.number(),selected);refreshBookmarks();
    }
    @Override public void refreshBookmarks() {
        if(surah==null)return;
        bookmarks=actions.bookmarks(surah.number());text.bookmarks(bookmarks);showAyah();
    }
    private void applyRepeat() {
        if(syncingRepeat)return;
        var choice="oneAyah".equals(scope.getValue())?SurahPlayer.Scope.AYAH:SurahPlayer.Scope.SURAH;
        int count="forever".equals(repeat.getValue())?0:"twice".equals(repeat.getValue())?2:1;
        if(!player.repeat(choice,count,selected)){scope.setValue("wholeSurah");actions.notice("notTimed");}
    }
    @Override public void show(QuranText.Surah value,String reciter,int readingAyah) {
        if(!value.equals(surah))page.showFirstPage();
        surah=value;SurahHeading.show(title,value,i18n);
        bookmarks=actions.bookmarks(value.number());syncingRepeat=true;
        scope.setValue(player.scope()==SurahPlayer.Scope.AYAH?"oneAyah":"wholeSurah");
        repeat.setValue(player.repeatCount()==0?"forever":player.repeatCount()==2?"twice":"once");
        reciting=player.ayahProperty().get();
        syncingRepeat=false;selected=Math.clamp(follow.isSelected()&&reciting>0?reciting:readingAyah,1,value.verses().size());
        text.show(value,selected,bookmarks);text.reciting(reciting);showAyah();refresh();
    }
    @Override public void selectAyah(int ayah){selected=ayah;text.select(ayah);showAyah();refresh();}
    public int selectedAyah(){return selected;}
    @Override public void focusText(){text.requestFocus();}
    @Override public void fontSize(double value) {
        text.fontSize(value);
    }
    @Override public void fontFace(QuranFont value){text.fontFace(value);}
    @Override public void highlight() {
        reciting=player.ayahProperty().get();text.reciting(reciting);
        if(follow.isSelected()&&reciting>0&&reciting!=selected){selected=reciting;text.select(reciting);showAyah();}
        refresh();
    }
    private boolean needsDownload() {
        return player.stateProperty().get()==SurahPlayer.State.EMPTY&&(download==null||!download.ready());
    }
    private boolean downloading() {
        return download!=null&&Set.of("queued","downloading","verifying").contains(download.status());
    }
    @Override public void refresh() {
        if(surah==null)return;
        var state=player.stateProperty().get();String key;boolean disabled;
        if(needsDownload()) {
            key=download==null?"download":downloading()?download.status():"paused".equals(download.status())?"resume":"retry";
            disabled=downloading()||download==null&&!downloadAvailable;
        }else {
            key=state==SurahPlayer.State.PLAYING?"pause":"play";
            disabled=state==SurahPlayer.State.EMPTY||state==SurahPlayer.State.LOADING;
        }
        play.setText(i18n.text(key));play.setDisable(disabled);
        double position=player.positionProperty().get(),duration=player.durationProperty().get();
        int count=surah.verses().size(),current=reciting>0?reciting:selected;
        if(continuous())track.show(1,1,duration>0?position/duration:0);
        else {
            var range=player.range(current);
            track.show(count,current,range.isEmpty()?1:(position*1000-range.get().startMs())/Math.max(1,range.get().endMs()-range.get().startMs()));
        }
        elapsed.setText(state==SurahPlayer.State.EMPTY?"":ReaderPane.formatTime(position));
        total.setText(duration>0?ReaderPane.formatTime(duration):"");
        now.setText(i18n.text("surahTitle",surah.name(i18n.arabic()))+" · "+i18n.text("ayahOf",current,count));
        String note="";
        if(needsDownload()&&downloading())
            note=i18n.text(download.status())+(download.progress()>=0?" · "+(int)(download.progress()*100)+"%":"");
        else if(state==SurahPlayer.State.LOADING)note=i18n.text("state.LOADING");
        else if(state==SurahPlayer.State.ERROR)note=i18n.text("state.ERROR")+" "+player.errorProperty().get();
        else if(continuous())note=i18n.text("untimed");
        else if(needsDownload()&&!downloadAvailable)note=i18n.text("unavailable");
        status.setText(note);
    }
    /** Reflects whether the current surah can be, is being, or has been downloaded. */
    @Override public void download(boolean available,Download current){downloadAvailable=available;download=current;refresh();}
}
