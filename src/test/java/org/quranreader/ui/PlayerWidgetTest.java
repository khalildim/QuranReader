package org.quranreader.ui;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.event.*;
import javafx.geometry.NodeOrientation;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.stage.Screen;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.*;
import org.quranreader.SurahPlayer;
import org.quranreader.data.QuranText;
import org.quranreader.model.*;

@EnabledOnOs(OS.WINDOWS)
class PlayerWidgetTest {
    private static QuranText quran;
    private final List<String> calls=new CopyOnWriteArrayList<>();
    private SurahPlayer player;
    private PlayerWidget widget;
    private final Recitation husary=new Recitation("mahmoud-husary/r1","الحصري","Husary","murattal",List.of(1,2,3),false);

    @BeforeAll static void toolkit() throws Exception {
        quran=new QuranText();var started=new CountDownLatch(1);
        try {Platform.startup(started::countDown);} catch(IllegalStateException alreadyRunning){Platform.runLater(started::countDown);}
        assertTrue(started.await(15,TimeUnit.SECONDS));Platform.setImplicitExit(false);
    }
    private static <T> T get(Supplier<T> work) throws Exception {
        var task=new FutureTask<T>(work::get);Platform.runLater(task);return task.get(30,TimeUnit.SECONDS);
    }
    private static void fx(Runnable work) throws Exception {get(()->{work.run();return null;});}
    @BeforeEach void open() throws Exception {
        fx(()->{
            player=new SurahPlayer();
            widget=new PlayerWidget(player,quran.surahs(),new PlayerWidget.Actions(){
                public void toggle(){calls.add("toggle");}
                public void download(){calls.add("download");}
                public void surah(int number){calls.add("surah "+number);}
            });
            look("en");widget.show();
        });
    }
    private void look(String language) {
        var i18n=new I18n(language);
        var picker=new ReciterPicker(i18n,Recitation::nameEn,(chosen,local)->{widget.closePicker();calls.add(chosen.code());},()->{});
        picker.update(List.of(husary),List.of(),husary);
        var styles=new ArrayList<String>();
        for(String name:List.of("app.css","mushaf.css","widget.css"))styles.add(getClass().getResource("/org/quranreader/"+name).toExternalForm());
        widget.look(i18n,styles,true,false,picker,number->number==1);
        widget.update(quran.surah(2),"Husary",true,null);
    }
    @AfterEach void close() throws Exception {fx(()->{widget.close();player.close();});}
    private Node node(String id){return widget.window().getScene().lookup(id);}
    private Button button(String id){return (Button)node(id);}
    private static Download stored(String status) {
        return new Download("mahmoud-husary/r1",2,"compact",status,50,100,"a.mp3","","","");
    }

    @Test void oneButtonOffersTheNextUsefulStep() throws Exception {
        fx(()->{
            button("#widget-play").fire();
            widget.update(quran.surah(2),"Husary",true,stored("downloading"));
            assertTrue(button("#widget-play").isDisabled());assertTrue(((Label)node("#widget-status")).getText().contains("50%"));
            widget.update(quran.surah(2),"Husary",false,null);assertTrue(button("#widget-play").isDisabled(),"Not offered by this reciter");
            widget.update(quran.surah(2),"Husary",true,stored("ready"));assertTrue(button("#widget-play").isDisabled(),"Still being checked");
            player.load(Path.of("a.mp3"),Timings.EMPTY,5,60);
            assertFalse(button("#widget-play").isDisabled());assertFalse(node("#widget-status").isVisible());
            button("#widget-play").fire();button("#widget-previous").fire();button("#widget-next").fire();
        });
        assertEquals(List.of("download","toggle","surah 1","surah 3"),calls);
        fx(()->{
            widget.update(quran.surah(1),"Husary",true,null);assertTrue(button("#widget-previous").isDisabled());
            widget.update(quran.surah(114),"Husary",true,null);assertTrue(button("#widget-next").isDisabled());
        });
    }
    @Test void theTabHidesAndShowsThePanelAtBothEdges() throws Exception {
        for(boolean right:new boolean[]{true,false}) {
            fx(()->widget.rightProperty().set(right));Thread.sleep(300);
            var area=Screen.getPrimary().getVisualBounds();
            var bounds=get(()->node("#widget-panel").localToScreen(node("#widget-panel").getBoundsInLocal()));
            assertEquals(right?area.getMaxX():area.getMinX(),right?bounds.getMaxX():bounds.getMinX(),1.5,"The panel touches the edge");
            fx(()->button("#widget-tab").fire());Thread.sleep(600);
            assertFalse(get(()->node("#widget-panel").isVisible()));
            var tab=get(()->node("#widget-tab").localToScreen(node("#widget-tab").getBoundsInLocal()));
            assertEquals(right?area.getMaxX():area.getMinX(),right?tab.getMaxX():tab.getMinX(),1.5,"Only the tab stays at the edge");
            fx(()->button("#widget-tab").fire());Thread.sleep(600);
            assertTrue(get(()->node("#widget-panel").isVisible()&&!widget.foldedProperty().get()));
        }
    }
    /** The corner beside the tab is rounded away; the one at the edge of the screen is filled. */
    @Test void cornersAreRoundedOnlyBesideTheTabInBothLanguages() throws Exception {
        for(String language:List.of("en","ar"))for(boolean right:new boolean[]{true,false}) {
            fx(()->{look(language);widget.rightProperty().set(right);});Thread.sleep(200);
            fx(()->{
                var options=new SnapshotParameters();options.setFill(javafx.scene.paint.Color.WHITE);
                var root=widget.window().getScene().getRoot();var image=root.snapshot(options,null);var pixels=image.getPixelReader();
                int start=(int)(right?PlayerWidget.TAB+2:1),end=start+(int)PlayerWidget.PANEL-4;
                var outer=pixels.getColor(right?start:end,0);var edge=pixels.getColor(right?end:start,0);
                assertTrue(outer.getBlue()>.9,language+" "+right);assertTrue(edge.getBlue()<.6,language+" "+right);
            });
        }
    }
    @Test void fadesWhileTheMouseIsAwayAndFollowsTheSetting() throws Exception {
        fx(()->{
            widget.idleProperty().set(.3);
            // Away from wherever the mouse really is.
            var area=Screen.getPrimary().getVisualBounds();var mouse=new javafx.scene.robot.Robot().getMousePosition();
            widget.rightProperty().set(mouse.getX()<area.getMinX()+area.getWidth()/2);
        });
        for(int i=0;i<80&&get(()->node("#widget-tab").getParent().getOpacity())>.301;i++)Thread.sleep(100);
        assertEquals(.3,get(()->node("#widget-tab").getParent().getOpacity()),.01);
        fx(()->widget.idleProperty().set(.6));assertEquals(.6,get(()->node("#widget-tab").getParent().getOpacity()),.01);
        fx(()->button("#widget-surah").fire());Thread.sleep(500);
        assertEquals(1,get(()->node("#widget-tab").getParent().getOpacity()),.01,"Clear while a list is open");
    }
    private void mouse(EventType<MouseEvent> type,Node target,double x,double y) {
        boolean down=type!=MouseEvent.MOUSE_RELEASED;
        Event.fireEvent(target,new MouseEvent(type,0,0,x,y,MouseButton.PRIMARY,1,false,false,false,false,down,false,false,false,false,false,null));
    }
    @Test void draggingMovesItToTheOtherEdgeWithoutPressingAButton() throws Exception {
        var area=Screen.getPrimary().getVisualBounds();
        for(boolean folded:new boolean[]{false,true}) {
            fx(()->{widget.rightProperty().set(true);widget.heightProperty().set(0);widget.foldedProperty().set(folded);});Thread.sleep(500);
            fx(()->{
                var tab=node("#widget-tab");double x=area.getMaxX()-20,y=area.getMinY()+60;
                mouse(MouseEvent.MOUSE_PRESSED,tab,x,y);
                mouse(MouseEvent.MOUSE_DRAGGED,tab,x-300,y+50);mouse(MouseEvent.MOUSE_DRAGGED,tab,area.getMinX()+20,y+300);
                mouse(MouseEvent.MOUSE_RELEASED,tab,area.getMinX()+20,y+300);
            });
            Thread.sleep(600);
            assertFalse(get(()->widget.rightProperty().get()));assertEquals(folded,get(()->widget.foldedProperty().get()),"The tab was only the handle");
            assertEquals(area.getMinX(),get(()->widget.window().getX()),1.5);
            assertEquals(area.getMinY()+PlayerWidget.MARGIN+300,get(()->widget.window().getY()),2);
        }
        String place=get(widget::place);
        fx(()->{widget.rightProperty().set(true);widget.heightProperty().set(1);widget.restore(place);});
        assertEquals(place,get(widget::place));
        for(String broken:List.of("","right","left,NaN","right,x,1,2"))fx(()->widget.restore(broken));
        assertEquals(place,get(widget::place));
    }
    @Test void surahAndReciterAreChosenFromSearchableLists() throws Exception {
        for(String language:List.of("en","ar")) {
            calls.clear();
            fx(()->{look(language);button("#widget-surah").fire();});Thread.sleep(300);
            assertEquals(language.equals("ar")?NodeOrientation.RIGHT_TO_LEFT:NodeOrientation.LEFT_TO_RIGHT,get(()->node("#widget-panel").getEffectiveNodeOrientation()));
            fx(()->{
                var root=widget.picker().getScene().getRoot();var search=(TextField)root.lookup("#widget-surah-search");
                search.setText("kahf");assertEquals(1,((ListView<?>)root.lookup("#widget-surah-list")).getItems().size());
                search.fireEvent(new ActionEvent());
            });
            fx(()->button("#widget-reciter").fire());Thread.sleep(300);
            fx(()->((TextField)widget.picker().getScene().getRoot().lookup("#reciter-search")).fireEvent(new ActionEvent()));
            assertEquals(List.of("surah 18","mahmoud-husary/r1"),calls);assertNull(get(widget::picker));
        }
    }
}
