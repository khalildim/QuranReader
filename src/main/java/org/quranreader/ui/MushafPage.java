package org.quranreader.ui;

import java.util.*;
import java.util.function.*;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.NodeOrientation;
import javafx.scene.control.*;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.*;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.quranreader.data.QuranText;

/** The Quran text of a surah as continuous mushaf lines, with one ayah selected. */
public final class MushafPage extends StackPane {
    public interface Actions {
        /** The user chose an ayah. */
        void select(int ayah);
        void play(int ayah);
        /** The first ayah in view once the user stops scrolling. */
        void reached(int ayah);
        void zoom(int direction);
    }
    private final I18n i18n;
    private final Actions actions;
    private final ListView<MushafSection.Part> list=new ListView<>();
    // Weak, because the list skin may discard and recreate its reusable cells.
    private final Set<Cell> cells=Collections.newSetFromMap(new WeakHashMap<>());
    /** Heights of the sections at the current width and text size; measuring them again would interrupt scrolling. */
    private final Map<MushafSection.Part,Double> heights=new IdentityHashMap<>();
    private double measuredWidth,measuredSize;
    private final Glide glide=new Glide(distance->flow().map(f->f.scrollPixels(distance)).orElse(0d));
    private QuranText.Surah surah;
    private Set<Integer> bookmarks=Set.of();
    private int selected=1,reciting;
    private double fontSize;
    private QuranFont fontFace=QuranFont.DEFAULT;
    private long revealGeneration,anchoredGeneration=-1;
    private int anchoredAyah=1;
    private boolean scrollbarGesture;
    private final PauseTransition settled=new PauseTransition(Duration.millis(700));

    public MushafPage(I18n i18n,double fontSize,Actions actions) {
        this.i18n=i18n;this.fontSize=fontSize;this.actions=actions;setMinSize(0,0);
        list.setId("mushaf-text");list.getStyleClass().add("mushaf-list");list.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
        list.setCellFactory(view->{var cell=new Cell(new MushafSection());cells.add(cell);return cell;});
        list.setAccessibleRoleDescription(i18n.text("read"));
        settled.setOnFinished(e->firstVisible().ifPresent(actions::reached));
        list.addEventFilter(ScrollEvent.SCROLL,e->{
            if(e.isShortcutDown()){if(e.getDeltaY()!=0)actions.zoom(e.getDeltaY()>0?1:-1);e.consume();return;}
            if(!glide.running()||anchoredGeneration==revealGeneration)glide.halt();
            revealGeneration++;settled.playFromStart();
            if(e.getDeltaY()!=0&&!e.isDirect()&&Glide.allowed()){
                // One step of the wheel is about two lines at every text size.
                glide.by(-e.getDeltaY()*fontSize*.12);e.consume();
            }
        });
        // Any deliberate interaction wins over a pending automatic scroll.
        list.addEventFilter(MouseEvent.MOUSE_PRESSED,e->{
            revealGeneration++;glide.halt();settled.stop();
            scrollbarGesture=onScrollbar(e.getTarget());
        });
        list.addEventFilter(MouseEvent.MOUSE_RELEASED,e->{
            if(scrollbarGesture){scrollbarGesture=false;settled.playFromStart();}
        });
        list.addEventFilter(KeyEvent.KEY_PRESSED,e->{
            if(surah==null||e.isShortcutDown()||e.isAltDown())return;
            int last=surah.verses().size();
            switch(e.getCode()) {
                case UP->choose(Math.max(1,selected-1),true);
                case DOWN->choose(Math.min(last,selected+1),true);
                case HOME->choose(1,true);
                case END->choose(last,true);
                case PAGE_UP,PAGE_DOWN->{
                    revealGeneration++;glide.by((e.getCode()==KeyCode.PAGE_UP?-.85:.85)*list.getHeight());
                    settled.playFromStart();
                }
                case ENTER->actions.play(selected);
                default->{return;}
            }
            e.consume();
        });
        list.widthProperty().addListener((o,old,value)->layoutChanged());
        list.heightProperty().addListener((o,old,value)->layoutChanged());
        getChildren().add(list);
    }
    private static boolean onScrollbar(Object target) {
        for(var node=target instanceof javafx.scene.Node n?n:null;node!=null;node=node.getParent())
            if(node instanceof ScrollBar)return true;
        return false;
    }
    private final class Cell extends WrappedCell<MushafSection.Part> {
        private final MushafSection section;
        Cell(MushafSection section) {
            super(list,section,20);this.section=section;
            section.setOnMouseMoved(e->section.hover(section.ayahAt(e.getX(),e.getY())));
            section.setOnMouseExited(e->section.hover(0));
            section.setOnMouseClicked(e->{
                if(e.getButton()!=MouseButton.PRIMARY||!e.isStillSincePress())return;
                int ayah=section.ayahAt(e.getX(),e.getY());
                if(e.getClickCount()==2)actions.play(ayah);else choose(ayah,false);
            });
        }
        /** Very long lines are tiring to follow, so wide windows keep a centred column. */
        @Override protected double contentWidth(double available){return Math.min(available,fontSize*30);}
        @Override protected void show(MushafSection.Part part) {
            // The text itself is set in layoutChildren, since lists also use cells only to ask for a height.
            requestLayout();
            setAccessibleText(i18n.text("ayah",part.first()+"–"+part.last()));
        }
        @Override protected double computePrefHeight(double width) {
            var part=getItem();if(isEmpty()||part==null)return super.computePrefHeight(width);
            double wide=width>0?width:getWidth()>0?getWidth():prefWidth(-1);
            if(wide!=measuredWidth||fontSize!=measuredSize){heights.clear();measuredWidth=wide;measuredSize=fontSize;}
            var known=heights.get(part);if(known!=null)return known;
            section.show(part,fontSize,fontFace);double height=super.computePrefHeight(wide);heights.put(part,height);return height;
        }
        @Override protected void layoutChildren() {
            if(!isEmpty()&&getItem()!=null){section.show(getItem(),fontSize,fontFace);mark();section.applyCss();}
            super.layoutChildren();
        }
        private boolean ready(){return !isEmpty()&&getItem()!=null&&section.part()==getItem();}
        void mark(){if(ready())section.state(selected,reciting,bookmarks);}
    }
    private void choose(int ayah,boolean reveal) {
        selected=ayah;cells.forEach(Cell::mark);actions.select(ayah);
        if(reveal)keepVisible(ayah,true);
    }
    public void show(QuranText.Surah value,int ayah,Set<Integer> bookmarks) {
        boolean same=value.equals(surah);surah=value;this.bookmarks=bookmarks;
        if(!same){heights.clear();list.getItems().setAll(MushafSection.split(value));}
        select(ayah,same);
    }
    /** Selects and reveals an ayah without reporting it as the user's choice. */
    public void select(int ayah){select(ayah,true);}
    private void select(int ayah,boolean smooth){selected=ayah;cells.forEach(Cell::mark);keepVisible(ayah,smooth);}
    public void reciting(int ayah){reciting=ayah;cells.forEach(Cell::mark);}
    public void bookmarks(Set<Integer> value){bookmarks=value;cells.forEach(Cell::mark);}
    public void fontSize(double value){if(value==fontSize)return;fontSize=value;list.refresh();layoutChanged();}
    public void fontFace(QuranFont value){if(value==fontFace)return;fontFace=value;heights.clear();list.refresh();layoutChanged();}
    public int selected(){return selected;}
    @Override public void requestFocus(){list.requestFocus();}

    @SuppressWarnings("unchecked")
    private Optional<VirtualFlow<Cell>> flow(){return Optional.ofNullable((VirtualFlow<Cell>)list.lookup(".virtual-flow"));}
    private Optional<Cell> cell(int ayah) {
        return cells.stream().filter(c->c.ready()&&c.isVisible()&&c.getScene()!=null&&c.section.contains(ayah)
                &&c.getItem()!=null&&c.getItem().surah()==surah).findFirst();
    }
    /** Distance of an ayah below the top of the page, if its section is laid out. */
    private OptionalDouble offset(int ayah) {
        var cell=cell(ayah);if(cell.isEmpty())return OptionalDouble.empty();
        var section=cell.get().section;
        return OptionalDouble.of(section.localToScene(0,section.top(ayah)).getY()-list.localToScene(0,0).getY());
    }
    private Optional<Integer> firstVisible() {
        double top=list.localToScene(0,0).getY();
        return cells.stream().filter(c->c.ready()&&c.isVisible()&&c.getScene()!=null)
                .filter(c->{var b=c.localToScene(c.getBoundsInLocal());return b.getMaxY()>top+fontSize&&b.getMinY()<=top+fontSize;})
                .findFirst().map(c->c.section.ayahAt(c.section.getWidth()/2,c.section.sceneToLocal(0,top+fontSize).getY()));
    }
    /** A smooth move is used where the reader can follow it; a new surah or size appears in place. */
    private void keepVisible(int ayah,boolean smooth) {
        settled.stop();
        glide.halt();
        if(ayah>1&&list.getHeight()<=0) {
            // A new page would briefly show the first ayah; wait for the saved one, but never for long.
            list.setOpacity(0);
            var limit=new PauseTransition(Duration.millis(1500));limit.setOnFinished(e->list.setOpacity(1));limit.play();
        }
        long generation=++revealGeneration;anchoredGeneration=generation;anchoredAyah=ayah;
        Platform.runLater(()->reveal(ayah,generation,0,0,smooth));
    }
    /** Until the user moves, resizing or changing the text size keeps the same ayah in view. */
    private void layoutChanged(){if(anchoredGeneration==revealGeneration)keepVisible(anchoredAyah,false);}
    /** Sections are only measured once laid out, so repeat until the ayah has stayed in view, unless the user moves. */
    private void reveal(int ayah,long generation,int attempt,int settled,boolean smooth) {
        if(generation!=revealGeneration||attempt>=60||settled>=3)return;
        if(smooth&&generation==revealGeneration&&glideTo(ayah)){wait(ayah,generation,attempt,0,true);return;}
        boolean visible=false;
        if(list.getScene()!=null&&list.getHeight()>0&&list.getSkin()!=null)
            for(int pass=0;pass<4&&!visible;pass++)visible=bring(ayah);
        if(visible)list.setOpacity(1);
        int next=visible?settled+1:0;
        wait(ayah,generation,attempt,next,smooth);
    }
    private void wait(int ayah,long generation,int attempt,int settled,boolean smooth) {
        var wait=new PauseTransition(Duration.millis(60));
        wait.setOnFinished(e->reveal(ayah,generation,attempt+1,settled,smooth));wait.play();
    }
    /** Whether the page is on its way to an ayah that is near enough to glide to. */
    private boolean glideTo(int ayah) {
        if(glide.running())return true;
        if(!Glide.allowed()||list.getScene()==null||list.getHeight()<=0||list.getOpacity()<1)return false;
        var offset=offset(ayah);if(offset.isEmpty())return false;
        double y=offset.getAsDouble(),height=list.getHeight();
        if(y>=0&&y<=height*.55||Math.abs(y)>height*2)return false;
        double distance=y-(ayah==1?0:height*.15);
        if(Math.abs(distance)<1)return false;
        glide.by(distance);return true;
    }
    private boolean bring(int ayah) {
        list.applyCss();list.layout();
        if(ayah==1){list.scrollTo(0);list.layout();return offset(1).stream().anyMatch(y->Math.abs(y)<fontSize*2);}
        var offset=offset(ayah);
        if(offset.isEmpty()) {
            for(int i=0;i<list.getItems().size();i++)
                if(list.getItems().get(i).last()>=ayah){list.scrollTo(i);break;}
            list.layout();return false;
        }
        double y=offset.getAsDouble(),height=list.getHeight();
        if(y>=0&&y<=height*.55)return true;
        // Near the end of the surah the page cannot move further, and the ayah is already in view.
        double moved=flow().map(f->f.scrollPixels(y-height*.15)).orElse(0d);
        list.layout();return Math.abs(moved)<1&&y>=0&&y<height-fontSize;
    }
}
