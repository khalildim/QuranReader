package org.quranreader.ui;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.layout.StackPane;
import javafx.scene.text.*;
import javafx.stage.Stage;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.*;
import org.quranreader.data.QuranText;

@EnabledOnOs(OS.WINDOWS)
class MushafDesignTest {
    private static QuranText quran;
    @BeforeAll static void toolkit() throws Exception {
        quran=new QuranText();
        var started=new CountDownLatch(1);
        try {Platform.startup(started::countDown);} catch(IllegalStateException alreadyRunning){Platform.runLater(started::countDown);}
        assertTrue(started.await(15,TimeUnit.SECONDS));Platform.setImplicitExit(false);
        fx(()->Font.loadFont(MushafDesignTest.class.getResourceAsStream("/fonts/AmiriQuran-Regular.ttf"),30));
    }
    private static void fx(Runnable work) throws Exception {
        var task=new FutureTask<Void>(work,null);Platform.runLater(task);task.get(30,TimeUnit.SECONDS);
    }
    @Test void everySurahIsShownVerbatimAndInOrder() throws Exception {
        fx(()->{
            for(int number=1;number<=114;number++) {
                var surah=quran.surah(number);int next=1;
                for(var part:MushafSection.split(surah)) {
                    assertEquals(next,part.first(),"Surah "+number+" must not skip or repeat an ayah");
                    var section=new MushafSection();section.show(part,30);
                    var shown=section.lookupAll(".mushaf-text").stream().map(n->((Text)n).getText()).toList();
                    var numbers=section.lookupAll(".mushaf-number").stream().map(n->((Text)n).getText()).toList();
                    assertEquals(part.last()-part.first()+1,shown.size());
                    for(int ayah=part.first();ayah<=part.last();ayah++) {
                        int basmala=ayah==1?MushafSection.basmalaLength(surah):0;String text=surah.verses().get(ayah-1).text();
                        if(basmala>0)assertEquals(text.substring(0,basmala),((javafx.scene.control.Label)section.lookup(".mushaf-basmala")).getText());
                        assertEquals((basmala>0?text.substring(basmala+1):text)+" ",shown.get(ayah-part.first()),number+":"+ayah);
                        assertEquals(MushafSection.number(ayah),numbers.get(ayah-part.first()));
                    }
                    next=part.last()+1;
                }
                assertEquals(surah.verses().size()+1,next);
                assertEquals(number!=1&&number!=9,MushafSection.basmalaLength(surah)>0,"Basmala line of surah "+number);
            }
        });
    }
    @Test void aLateAyahOfTheLongestSurahIsBroughtIntoView() throws Exception {
        var stage=new AtomicReference<Stage>();var page=new AtomicReference<MushafPage>();var picked=new AtomicInteger();
        try {
            fx(()->{
                page.set(new MushafPage(new I18n("en"),30,new MushafPage.Actions(){
                    public void select(int ayah){picked.set(ayah);} public void play(int ayah){} public void reached(int ayah){} public void zoom(int d){}
                }));
                stage.set(new Stage());stage.get().setScene(new Scene(new StackPane(page.get()),560,520));stage.get().show();
                page.get().show(quran.surah(2),255,Set.of(255));
            });
            assertShown(page.get(),255);
            fx(()->page.get().fontSize(44));assertShown(page.get(),255);
            fx(()->page.get().fontFace(QuranFont.SCHEHERAZADE));assertShown(page.get(),255);
            fx(()->page.get().fontFace(QuranFont.HAFS));assertShown(page.get(),255);
            fx(()->stage.get().setWidth(420));assertShown(page.get(),255);
            fx(()->page.get().select(1));assertShown(page.get(),1);
            fx(()->page.get().select(286));assertShown(page.get(),286);
            // The middle of the last line of an ayah belongs to that ayah.
            fx(()->{
                var section=section(page.get(),286);var spot=section.lookupAll(".selected").iterator().next();
                var point=section.sceneToLocal(spot.localToScene(spot.getBoundsInLocal()));
                assertEquals(286,section.ayahAt(point.getCenterX(),point.getCenterY()));
            });
            assertEquals(0,picked.get(),"Only the user's own choice may be reported");
        } finally {fx(()->stage.get().close());}
    }
    private static MushafSection section(MushafPage page,int ayah) {
        return page.lookupAll(".list-cell").stream().map(n->(javafx.scene.control.ListCell<?>)n).filter(c->c.isVisible()&&!c.isEmpty())
                .flatMap(c->c.lookupAll("*").stream()).filter(MushafSection.class::isInstance).map(MushafSection.class::cast)
                .filter(s->s.contains(ayah)).findFirst().orElse(null);
    }
    private static void assertShown(MushafPage page,int ayah) throws Exception {
        Thread.sleep(900);
        fx(()->{
            var section=section(page,ayah);assertNotNull(section,"Section of ayah "+ayah);
            var list=(ListView<?>)page.lookup("#mushaf-text");
            double y=section.localToScene(0,section.top(ayah)).getY()-list.localToScene(0,0).getY();
            assertTrue(y>=-1&&y<list.getHeight()-20,"Ayah "+ayah+" must be in view, but starts at "+y);
            assertEquals(1,list.getOpacity());
        });
    }
    @Test void aPanelOpensAboveThePlayerInsideTheWindowAndClosesAgain() throws Exception {
        fx(()->{
            for(String language:new String[]{"ar","en"})for(double width:new double[]{1300,700}) {
                var page=new javafx.beans.property.SimpleStringProperty("read");var opener=new javafx.scene.control.Button("Reciter");
                var pages=new LinkedHashMap<String,javafx.scene.Node>();
                pages.put("read",new javafx.scene.layout.Region());pages.put("library",new javafx.scene.layout.Region());
                var bar=new javafx.scene.layout.HBox(opener);bar.setPrefHeight(90);
                var shell=new MushafShell(new I18n(language),page,new javafx.scene.layout.Region(),pages,bar);
                if(language.equals("ar"))shell.setNodeOrientation(javafx.geometry.NodeOrientation.RIGHT_TO_LEFT);
                new Scene(shell,width,560);shell.applyCss();shell.layout();
                var panel=new javafx.scene.layout.Region();shell.openPanel(panel,opener);
                var bounds=panel.localToScene(panel.getBoundsInLocal());
                assertTrue(bounds.getMinX()>=0&&bounds.getMaxX()<=width&&bounds.getMinY()>=0,"Panel must stay inside: "+bounds);
                assertTrue(bounds.getHeight()>=300);assertTrue(bounds.getMaxY()<=bar.localToScene(0,0).getY());
                assertEquals(language.equals("ar"),bounds.getCenterX()>width/2,"The panel opens on the side of its button");
                page.set("library");assertNull(panel.getParent(),"Leaving the page closes the panel");
                shell.closePanel();
            }
        });
    }
    /** Laid out in a scene of its own; positions are counted from the right, as in the app. */
    private static MushafSection laidOut(int surah,double width) {
        return laidOut(surah,width,QuranFont.DEFAULT);
    }
    private static MushafSection laidOut(int surah,double width,QuranFont face) {
        var section=new MushafSection();section.show(MushafSection.split(quran.surah(surah)).getFirst(),30,face);
        var root=new StackPane(section);new Scene(root,width,4000);root.applyCss();root.layout();return section;
    }
    private static List<javafx.scene.shape.Rectangle> boxes(MushafSection section) {
        return section.lookupAll(".ayah-mark.selected").stream().map(n->(javafx.scene.shape.Rectangle)n).toList();
    }
    @Test void theHighlightCoversEveryLetterOfTheAyah() throws Exception {
        fx(()->{
            for(var face:QuranFont.values())for(int surah:new int[]{2,67})for(double width:new double[]{420,560,777}) {
                var part=MushafSection.split(quran.surah(surah)).getFirst();
                for(int ayah=part.first();ayah<=Math.min(part.last(),8);ayah++) {
                    var section=laidOut(surah,width,face);section.state(ayah,0,Set.of());var boxes=boxes(section);assertFalse(boxes.isEmpty());
                    String wanted=section.lookupAll(".mushaf-text").stream().map(n->((Text)n).getText()).toList().get(ayah-part.first());
                    // Leave only this ayah's ink.
                    section.lookupAll(".mushaf-text").forEach(n->n.setOpacity(((Text)n).getText().equals(wanted)?1:0));
                    section.lookupAll(".mushaf-number").forEach(n->n.setOpacity(0));section.lookupAll(".mushaf-basmala").forEach(n->n.setOpacity(0));
                    section.lookupAll(".ayah-mark").forEach(n->n.setOpacity(0));
                    var layer=boxes.getFirst().getParent();var image=section.getScene().getRoot().snapshot(null,null);
                    var areas=boxes.stream().map(b->layer.localToScene(new javafx.geometry.BoundingBox(b.getX(),b.getY(),b.getWidth(),b.getHeight()))).toList();
                    var pixels=image.getPixelReader();int ink=0;
                    for(var area:areas)for(int y=(int)(area.getCenterY()-12);y<area.getCenterY()+12;y++)for(int x=0;x<(int)image.getWidth();x++)
                        if(pixels.getColor(x,y).getBrightness()<.5) {
                            ink++;assertTrue(x>=area.getMinX()-1&&x<=area.getMaxX()+1,"Letter outside the highlight at "+x+" of "+area+" in "+surah+":"+ayah+", width "+width);
                        }
                    assertTrue(ink>20,"The ayah itself must be visible");
                    for(var box:boxes)for(double x:new double[]{box.getX()+8,box.getX()+box.getWidth()/2,box.getX()+box.getWidth()-8}) {
                        var point=section.sceneToLocal(layer.localToScene(x,box.getY()+box.getHeight()/2));
                        assertEquals(ayah,section.ayahAt(point.getX(),point.getY()),"The mouse picks the ayah whose highlight it is on");
                    }
                }
            }
        });
    }
    @Test void theHighlightMovesToTheNextAyahAndEndsExactlyThere() throws Exception {
        var section=new AtomicReference<MushafSection>();var expected=new AtomicReference<List<String>>();
        var motion=new AtomicBoolean();
        fx(()->{
            motion.set(!Platform.getPreferences().isReducedMotion());
            var direct=laidOut(2,560);direct.state(6,0,Set.of());direct.getScene().getRoot().layout();
            section.set(laidOut(2,560));section.get().state(3,0,Set.of());
        });
        Thread.sleep(800);
        var before=new AtomicReference<List<String>>();
        fx(()->{before.set(shape(section.get()));section.get().state(6,0,Set.of());if(motion.get())assertEquals(before.get().getFirst(),shape(section.get()).getFirst(),"The movement starts where the highlight was");});
        Thread.sleep(800);
        fx(()->{
            var fresh=laidOut(2,560);fresh.state(6,0,Set.of());fresh.show(fresh.part(),31);fresh.show(fresh.part(),30);fresh.getScene().getRoot().layout();
            expected.set(shape(fresh));assertEquals(expected.get(),shape(section.get()));
            assertTrue(boxes(section.get()).stream().allMatch(b->b.getOpacity()==1));
        });
    }
    private static List<String> shape(MushafSection section) {
        return boxes(section).stream().map(b->Math.round(b.getX())+","+Math.round(b.getY())+","+Math.round(b.getWidth())+","+Math.round(b.getHeight())).toList();
    }
    @Test void scrollingStartsAndStopsSoftlyAndGoesExactlyAsFarAsAsked() throws Exception {
        fx(()->{
            if(!Glide.allowed())return;
            var steps=new ArrayList<Double>();var glide=new Glide(distance->{steps.add(distance);return distance;});
            glide.by(200);glide.by(100);long now=1;
            for(int frame=0;frame<200&&glide.running();frame++)glide.handle(now+=16_666_667);
            assertFalse(glide.running());assertTrue(steps.size()>20&&steps.size()<70,"Frames: "+steps.size());
            assertEquals(300,steps.stream().mapToDouble(d->d).sum(),1);
            assertTrue(steps.stream().allMatch(d->d>=0),"It must not swing back");
            double fastest=Collections.max(steps);assertTrue(steps.getFirst()<fastest&&steps.getLast()<fastest/10,"Soft start and stop");
            // At the end of the page the movement ends as well.
            var stuck=new Glide(distance->0);stuck.by(500);for(int frame=0;frame<30&&stuck.running();frame++)stuck.handle(now+=16_666_667);
            assertFalse(stuck.running());
        });
    }
    @Test void theTitleFontCanWriteEverySurahNameAndStartsItAtTheEdge() throws Exception {
        fx(()->{
            try(var stream=MushafDesignTest.class.getResourceAsStream("/fonts/ReaderKufi.ttf");var again=MushafDesignTest.class.getResourceAsStream("/fonts/ReaderKufi.ttf")) {
                var font=javafx.scene.text.Font.loadFont(stream,40);assertEquals("Reader Kufi",font.getFamily());
                var awt=java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT,again);
                for(var surah:new QuranText().surahs()) {
                    assertEquals(-1,awt.canDisplayUpTo(surah.name(true)));assertEquals(-1,awt.canDisplayUpTo(surah.name(false)));
                    var text=new javafx.scene.text.Text(surah.name(true));text.setFont(font);
                    var group=new javafx.scene.Group(text);new Scene(group);
                    var view=new javafx.scene.SnapshotParameters();view.setViewport(new javafx.geometry.Rectangle2D(-40,-50,400,90));
                    var image=group.snapshot(view,null);int right=-1;
                    for(int x=399;x>=0&&right<0;x--)for(int y=0;y<90;y++)if((image.getPixelReader().getArgb(x,y)&255)<128){right=x-40;break;}
                    // Letters with separate dots used to push the whole name away from the edge.
                    assertEquals(text.getLayoutBounds().getMaxX(),right,5,surah.name(true));
                }
            } catch(java.io.IOException|java.awt.FontFormatException e){throw new AssertionError(e);}
        });
    }
    @Test void theBasmalaIsAsLargeAsTheQuranText() throws Exception {
        fx(()->{
            var section=new MushafSection();section.show(MushafSection.split(quran.surah(2)).getFirst(),30,QuranFont.DEFAULT);
            var root=new StackPane(section);root.getStyleClass().add("mushaf-list");var scene=new Scene(root,600,4000);
            scene.getStylesheets().addAll(getClass().getResource("/org/quranreader/app.css").toExternalForm(),getClass().getResource("/org/quranreader/mushaf.css").toExternalForm());
            root.applyCss();root.layout();
            var basmala=(Label)section.lookup(".mushaf-basmala");
            assertEquals(30,basmala.getFont().getSize());assertEquals(QuranFont.DEFAULT.family(),basmala.getFont().getFamily());
        });
    }
}
