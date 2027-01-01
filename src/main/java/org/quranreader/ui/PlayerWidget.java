package org.quranreader.ui;

import java.util.*;
import java.util.function.IntPredicate;
import javafx.animation.*;
import javafx.beans.InvalidationListener;
import javafx.beans.property.*;
import javafx.collections.ListChangeListener;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.stage.*;
import javafx.util.Duration;
import org.quranreader.SurahPlayer;
import org.quranreader.data.QuranText;
import org.quranreader.model.Download;

/**
 * A small player that stays at the left or right edge of a screen, above other programs. Its tab slides it out of
 * sight and back, and it turns transparent while the mouse is elsewhere.
 */
public final class PlayerWidget implements AutoCloseable {
    public interface Actions {
        void toggle();
        void download();
        void surah(int number);
    }
    static final double PANEL=350,TAB=26,HEIGHT=146,MARGIN=12;
    /** A widget fainter than this could no longer be found. */
    public static final double FAINTEST=.15;
    private final SurahPlayer player;
    private final List<QuranText.Surah> surahs;
    private final Actions actions;
    private final BooleanProperty right=new SimpleBooleanProperty(true),folded=new SimpleBooleanProperty();
    /** Between 0 at the top and 1 at the bottom of the screen. */
    private final DoubleProperty height=new SimpleDoubleProperty(.12),idle=new SimpleDoubleProperty(.45);
    /** Any point of the screen that holds the widget; null is the main screen. */
    private Point2D spot;

    private final Pane root=new Pane();
    private final HBox strip=new HBox();
    private final VBox panel=new VBox();
    /** The star pattern of the application's window, finer to suit the small panel. */
    private final Region lattice=new Region();
    private final javafx.scene.shape.Rectangle latticeShape=new javafx.scene.shape.Rectangle(PANEL+12,HEIGHT-4);
    private final Button tab=new Button(),surahChoice=new Button(),reciterChoice=new Button(),play=new Button();
    private Button previous,next;
    private final Label elapsed=new Label(),total=new Label(),status=new Label();
    private final ProgressBar progress=new ProgressBar(0);
    private final HBox time=new HBox(8,elapsed,progress,total);
    private StackPane playIcon,tabIcon;
    private Stage owner,stage;
    private Popup popup;
    private SurahPicker surahPicker;
    private ReciterPicker reciterPicker;
    private I18n i18n;
    private List<String> styles=List.of();
    private boolean mushaf,dark;
    private QuranText.Surah surah;
    private boolean available;
    private Download download;

    private final PauseTransition away=new PauseTransition(Duration.millis(600));
    private final FadeTransition fade=new FadeTransition(Duration.millis(220),strip);
    private final TranslateTransition slide=new TranslateTransition(Duration.millis(300),strip);
    private final DoubleProperty x=new SimpleDoubleProperty(),y=new SimpleDoubleProperty();
    private Timeline travel;
    private Point2D grip,from;
    private boolean dragging,docking;
    private final ListChangeListener<Screen> screens=change->dock(false);

    public PlayerWidget(SurahPlayer player,List<QuranText.Surah> surahs,Actions actions) {
        this.player=player;this.surahs=surahs;this.actions=actions;
        // The edges of a screen are physical, so only the controls inside the panel follow the language.
        root.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);root.setId("player-widget");root.getChildren().add(strip);
        strip.setAlignment(Pos.CENTER);strip.setPrefSize(PANEL+TAB,HEIGHT);strip.resize(PANEL+TAB,HEIGHT);
        fix(panel,PANEL,HEIGHT);panel.getStyleClass().add("widget-panel");panel.setId("widget-panel");
        lattice.setManaged(false);lattice.setMouseTransparent(true);lattice.resizeRelocate(0,0,PANEL,HEIGHT);lattice.setId("widget-pattern");
        latticeShape.setY(2);latticeShape.setArcWidth(28);latticeShape.setArcHeight(28);lattice.setClip(latticeShape);
        fix(tab,TAB,72);tab.setId("widget-tab");tab.getStyleClass().setAll("widget-tab");tab.setOnAction(e->folded.set(!folded.get()));
        surahChoice.setId("widget-surah");reciterChoice.setId("widget-reciter");play.setId("widget-play");status.setId("widget-status");
        for(var choice:List.of(surahChoice,reciterChoice)){
            choice.getStyleClass().add("widget-choice");choice.setMinWidth(0);choice.setMaxWidth(Double.MAX_VALUE);HBox.setHgrow(choice,Priority.ALWAYS);
            // Apart from the text, so that a long name is shortened without losing it.
            var arrow=new Region();arrow.getStyleClass().add("widget-arrow");fix(arrow,9,5);choice.setGraphic(arrow);choice.setContentDisplay(ContentDisplay.RIGHT);choice.setGraphicTextGap(8);
        }
        surahChoice.setPrefWidth(140);reciterChoice.setPrefWidth(180);
        surahChoice.setOnAction(e->{open(surahPicker,surahChoice);surahPicker.open(surah);});
        reciterChoice.setOnAction(e->{open(reciterPicker,reciterChoice);reciterPicker.open();});
        play.getStyleClass().add("widget-play");play.setOnAction(e->{if(needsDownload())actions.download();else actions.toggle();});
        HBox.setHgrow(progress,Priority.ALWAYS);progress.setMaxWidth(Double.MAX_VALUE);progress.setMinWidth(0);
        time.setAlignment(Pos.CENTER);time.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
        elapsed.setMinWidth(Region.USE_PREF_SIZE);total.setMinWidth(Region.USE_PREF_SIZE);

        strip.hoverProperty().addListener((o,old,value)->attention());
        away.setOnFinished(e->fade(idle.get()));
        idle.addListener((o,old,value)->{if(!awake()){away.stop();fade.stop();strip.setOpacity(value.doubleValue());}});
        folded.addListener((o,old,value)->{closePicker();showTab();fold(true);});
        right.addListener((o,old,value)->{arrange();dock(false);});
        height.addListener((o,old,value)->dock(false));
        x.addListener((o,old,value)->{if(stage!=null)stage.setX(value.doubleValue());});
        y.addListener((o,old,value)->{if(stage!=null)stage.setY(value.doubleValue());});
        strip.addEventFilter(MouseEvent.MOUSE_PRESSED,this::grip);
        strip.addEventFilter(MouseEvent.MOUSE_DRAGGED,this::drag);
        strip.addEventFilter(MouseEvent.MOUSE_RELEASED,this::drop);
        InvalidationListener playback=o->refresh();
        player.stateProperty().addListener(playback);player.positionProperty().addListener(playback);player.durationProperty().addListener(playback);
        arrange();
    }
    private static void fix(Region node,double width,double height){node.setMinSize(width,height);node.setPrefSize(width,height);node.setMaxSize(width,height);}
    public BooleanProperty rightProperty(){return right;}
    public BooleanProperty foldedProperty(){return folded;}
    public DoubleProperty heightProperty(){return height;}
    public DoubleProperty idleProperty(){return idle;}
    public boolean isShowing(){return stage!=null&&stage.isShowing();}
    Stage window(){return stage;}
    Popup picker(){return popup;}

    /** Where the widget is, in a form that {@link #restore} understands. */
    public String place(){return (right.get()?"right":"left")+","+height.get()+(spot==null?"":","+spot.getX()+","+spot.getY());}
    public void restore(String saved) {
        try {
            var parts=saved.split(",");double level=Double.parseDouble(parts[1]);
            if(!Double.isFinite(level))return;
            if(parts.length==4)spot=new Point2D(Double.parseDouble(parts[2]),Double.parseDouble(parts[3]));
            height.set(Math.clamp(level,0,1));right.set(!parts[0].equals("left"));
        } catch(RuntimeException ignored){} // Nothing saved yet, or unreadable: the usual place.
    }

    /** Follows the language and design of the application. The picker is supplied by it, as in its other pages. */
    public void look(I18n i18n,List<String> styles,boolean mushaf,boolean dark,ReciterPicker reciters,IntPredicate local) {
        closePicker();this.i18n=i18n;this.styles=styles;this.mushaf=mushaf;this.dark=dark;reciterPicker=reciters;
        reciters.setPadding(Insets.EMPTY);
        surahPicker=new SurahPicker(i18n,surahs,local,number->{closePicker();actions.surah(number);});
        previous=Icons.button("previous",i18n.text("previous"),()->actions.surah(surah.number()-1));previous.setId("widget-previous");
        next=Icons.button("next",i18n.text("next"),()->actions.surah(surah.number()+1));next.setId("widget-next");
        playIcon=Icons.of("play");play.setGraphic(playIcon);tabIcon=Icons.of("nextAyah");tab.setGraphic(tabIcon);
        var choices=new HBox(8,surahChoice,reciterChoice);
        var transport=new HBox(14,previous,play,next);transport.setAlignment(Pos.CENTER);transport.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
        var footer=new StackPane(time,status);footer.setMinHeight(20);
        lattice.setBackground(mushaf?MushafShell.lattice(36,.7):null);
        panel.getChildren().setAll(lattice,choices,transport,footer);panel.setSpacing(6);panel.setAlignment(Pos.CENTER);
        panel.setNodeOrientation(i18n.arabic()?NodeOrientation.RIGHT_TO_LEFT:NodeOrientation.LEFT_TO_RIGHT);shape();
        surahChoice.setAccessibleText(i18n.text("surahs"));reciterChoice.setTooltip(new Tooltip(i18n.text("chooseReciter")));
        surahChoice.setTooltip(new Tooltip(i18n.text("widgetSurah")));
        root.getStyleClass().remove("mushaf");if(mushaf)root.getStyleClass().add("mushaf");
        if(stage!=null)stage.getScene().getStylesheets().setAll(styles);
        dark(dark);showTab();refresh();
    }
    public void dark(boolean value){dark=value;root.getStyleClass().remove("dark");if(value)root.getStyleClass().add("dark");}

    /** What the application currently has selected. */
    public void update(QuranText.Surah surah,String reciter,boolean available,Download download) {
        this.surah=surah;this.available=available;this.download=download;
        surahChoice.setText(surah.number()+"  "+surah.name(i18n.arabic()));reciterChoice.setText(reciter);
        refresh();
    }
    private boolean needsDownload() {
        return player.stateProperty().get()==SurahPlayer.State.EMPTY&&(download==null||!download.ready());
    }
    private void refresh() {
        if(i18n==null||surah==null)return;
        var state=player.stateProperty().get();boolean fetch=needsDownload(),playing=state==SurahPlayer.State.PLAYING;
        String kept=download==null?"":download.status();
        boolean busy=fetch&&Set.of("queued","downloading","verifying").contains(kept);
        String key=fetch?download==null||busy?"download":kept.equals("paused")?"resume":"retry":playing?"pause":"play";
        Icons.set(playIcon,fetch?"library":playing?"pause":"play");Icons.label(play,i18n.text(key));
        play.setDisable(fetch?busy||download==null&&!available:state==SurahPlayer.State.EMPTY||state==SurahPlayer.State.LOADING);
        previous.setDisable(surah.number()==1);next.setDisable(surah.number()==surahs.size());
        String note="";
        if(busy)note=i18n.text(kept)+(download.progress()>=0?" · "+(int)(download.progress()*100)+"%":"");
        else if(fetch)note=i18n.text(download!=null?kept:available?"widgetDownload":"unavailable");
        else if(state==SurahPlayer.State.LOADING)note=i18n.text("state.LOADING");
        else if(state==SurahPlayer.State.ERROR)note=i18n.text("failedPlayback");
        status.setText(note);status.setVisible(!note.isEmpty());time.setVisible(note.isEmpty());
        double at=player.positionProperty().get(),length=player.durationProperty().get();
        elapsed.setText(ReaderPane.formatTime(at));total.setText(length>0?ReaderPane.formatTime(length):"");
        progress.setProgress(length>0?Math.clamp(at/length,0,1):0);
    }

    public void show() {
        if(isShowing())return;
        if(stage==null) {
            // An invisible owner of its own keeps the widget off the taskbar and on screen while the application is minimized.
            owner=new Stage(StageStyle.UTILITY);owner.setOpacity(0);owner.setScene(new Scene(new Region(),1,1));
            stage=new Stage(StageStyle.TRANSPARENT);stage.initOwner(owner);stage.setAlwaysOnTop(true);stage.setResizable(false);
            var scene=new Scene(root,PANEL+TAB,HEIGHT,Color.TRANSPARENT);scene.getStylesheets().setAll(styles);stage.setScene(scene);
            stage.setTitle(i18n.text("widget"));Screen.getScreens().addListener(screens);
        }
        owner.setX(area().getMinX());owner.setY(area().getMinY());owner.show();
        stage.setWidth(PANEL+TAB);stage.setHeight(HEIGHT);
        fold(false);dock(false);strip.setOpacity(1);stage.show();
        // Long enough to be noticed before it turns transparent.
        away.setDuration(Duration.seconds(2.5));attention();away.setDuration(Duration.millis(600));
    }
    public void hide(){closePicker();away.stop();if(stage!=null){stage.hide();owner.hide();}}
    @Override public void close(){hide();Screen.getScreens().removeListener(screens);}

    private boolean awake(){return strip.isHover()||dragging||popup!=null&&popup.isShowing();}
    private void attention(){if(awake()){away.stop();fade(1);}else away.playFromStart();}
    private void fade(double value) {
        fade.stop();
        if(!Glide.allowed()){strip.setOpacity(value);return;}
        fade.setFromValue(strip.getOpacity());fade.setToValue(value);fade.play();
    }

    /** The tab is always on the side that points into the screen. */
    private void arrange() {
        strip.getChildren().clear();strip.setAlignment(right.get()?Pos.CENTER_RIGHT:Pos.CENTER_LEFT);
        strip.getChildren().addAll(right.get()?List.of(tab,panel):List.of(panel,tab));
        edge(tab,right.get());shape();showTab();fold(false);
    }
    private static void edge(Node node,boolean right) {
        node.getStyleClass().removeAll("at-left","at-right");node.getStyleClass().add(right?"at-right":"at-left");
    }
    /** An Arabic panel is mirrored as a whole, its border included, while the edges of the screen are not. */
    private void shape() {
        boolean plain=right.get()!=(panel.getNodeOrientation()==NodeOrientation.RIGHT_TO_LEFT);edge(panel,plain);
        // The pattern stays inside the line, and runs past the edge of the screen where the panel has none.
        latticeShape.setX(plain?2:-14);
    }
    private void showTab() {
        if(tabIcon==null)return;
        Icons.set(tabIcon,right.get()!=folded.get()?"nextAyah":"previousAyah");
        Icons.label(tab,i18n.text(folded.get()?"widgetShow":"widgetHide"));
    }
    /** The window never moves for this: it ends at the edge of its screen, so nothing appears on a second screen beside it. */
    private void fold(boolean animated) {
        double target=folded.get()?right.get()?PANEL:-PANEL:0;
        slide.stop();panel.setVisible(true);
        Runnable done=()->panel.setVisible(!folded.get());
        if(!animated||!isShowing()||!Glide.allowed()){strip.setTranslateX(target);done.run();return;}
        slide.setInterpolator(Interpolator.SPLINE(.16,1,.3,1));slide.setFromX(strip.getTranslateX());slide.setToX(target);
        slide.setOnFinished(e->done.run());slide.play();
    }

    private Rectangle2D area() {
        if(spot!=null)for(var screen:Screen.getScreens())if(screen.getBounds().contains(spot))return screen.getVisualBounds();
        return Screen.getPrimary().getVisualBounds();
    }
    private void dock(boolean animated) {
        if(stage==null||dragging||docking)return;
        var area=area();double room=Math.max(0,area.getHeight()-HEIGHT-2*MARGIN);
        double toX=right.get()?area.getMaxX()-PANEL-TAB:area.getMinX(),toY=area.getMinY()+MARGIN+room*height.get();
        if(travel!=null)travel.stop();
        if(!animated||!Glide.allowed()) {
            x.set(toX);y.set(toY);stage.setX(toX);stage.setY(toY);return;
        }
        var ease=Interpolator.SPLINE(.16,1,.3,1);
        travel=new Timeline(new KeyFrame(Duration.millis(320),new KeyValue(x,toX,ease),new KeyValue(y,toY,ease)));travel.play();
    }

    private void grip(MouseEvent e) {
        if(!e.isPrimaryButtonDown())return;
        if(travel!=null)travel.stop();
        grip=new Point2D(e.getScreenX(),e.getScreenY());from=new Point2D(stage.getX(),stage.getY());
    }
    private void drag(MouseEvent e) {
        if(grip==null)return;
        var pointer=new Point2D(e.getScreenX(),e.getScreenY());
        if(!dragging&&pointer.distance(grip)<6){e.consume();return;}
        if(!dragging){dragging=true;closePicker();root.setCursor(Cursor.MOVE);}
        x.set(from.getX()+pointer.getX()-grip.getX());y.set(from.getY()+pointer.getY()-grip.getY());e.consume();
    }
    private void drop(MouseEvent e) {
        grip=null;if(!dragging)return;
        // A control that was used as the handle must not also act as a button.
        for(var node=e.getTarget() instanceof Node n?n:null;node!=null;node=node.getParent())if(node instanceof ButtonBase button)button.disarm();
        e.consume();root.setCursor(null);
        settle(new Point2D(e.getScreenX(),e.getScreenY()));dragging=false;dock(true);attention();
    }
    /** Chooses the nearer edge of the screen below the pointer, and keeps the height at which the widget was left. */
    private void settle(Point2D pointer) {
        spot=pointer;var area=area();boolean was=right.get();
        double centre=x.get()+(folded.get()?was?PANEL+TAB/2:TAB/2:(PANEL+TAB)/2);
        boolean now=centre>area.getMinX()+area.getWidth()/2;
        double room=Math.max(1,area.getHeight()-HEIGHT-2*MARGIN);
        docking=true;
        height.set(Math.clamp((y.get()-area.getMinY()-MARGIN)/room,0,1));right.set(now);
        // Changing sides moves the tab to the other end of the window; the eye should not notice.
        if(was!=now&&folded.get())x.set(x.get()+(was?PANEL:-PANEL));
        docking=false;
    }

    private void open(Region content,Node anchor) {
        closePicker();
        var sheet=new StackPane(content);sheet.getStyleClass().addAll("mushaf-sheet","quick-panel","widget-sheet");
        sheet.setNodeOrientation(panel.getNodeOrientation());
        var area=area();double width=Math.min(400,area.getWidth()),tall=Math.min(430,area.getHeight()-2*MARGIN);fix(sheet,width,tall);
        popup=new Popup();popup.setAutoHide(true);popup.getContent().add(sheet);
        var scene=popup.getScene();scene.getStylesheets().setAll(styles);if(dark)scene.getRoot().getStyleClass().add("dark");
        popup.setOnHidden(e->{sheet.getChildren().clear();attention();});
        double left=Math.clamp(anchor.localToScreen(anchor.getBoundsInLocal()).getCenterX()-width/2,area.getMinX(),area.getMaxX()-width);
        // Below the widget, or above it where there is no room.
        double below=stage.getY()+HEIGHT+4,above=stage.getY()-tall-4;
        double top=below+tall<=area.getMaxY()?below:above>=area.getMinY()?above:area.getMaxY()-tall;
        popup.show(stage,left,top);attention();
    }
    public void closePicker(){if(popup!=null){popup.hide();popup=null;}}
}
