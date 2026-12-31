package org.quranreader.ui;

import java.util.*;
import javafx.geometry.*;
import javafx.scene.control.Label;
import javafx.scene.layout.*;
import javafx.scene.text.*;
import org.quranreader.data.QuranText;

/**
 * A run of consecutive ayahs set as continuous justified text. A whole long surah is too slow to lay out
 * as one block, so the page shows several of these in a virtualised list.
 */
final class MushafSection extends Region {
    /** Ayahs first to last of a surah, both included. */
    record Part(QuranText.Surah surah,int first,int last) {}
    private static final int PART_LENGTH=650;
    private static final double SIDE=10,EDGE=7,GAP=6;
    private final Label basmala=new Label();
    private final TextFlow flow=new TextFlow();
    private final Pane marks=new Pane(),hover=new Pane();
    private final AyahMark chosen=new AyahMark(marks,"selected"),heard=new AyahMark(marks,"reciting"),pointed=new AyahMark(hover,"hovered");
    private final Map<Integer,Text> texts=new HashMap<>();
    private final Map<Integer,Text> numbers=new HashMap<>();
    private Part part;
    private double fontSize;
    private QuranFont fontFace;
    private int selected,reciting,hovered;
    private Set<Integer> bookmarks=Set.of();

    static List<Part> split(QuranText.Surah surah) {
        var parts=new ArrayList<Part>();int first=1,length=0;
        for(var verse:surah.verses()) {
            length+=verse.text().length();
            if(length>=PART_LENGTH){parts.add(new Part(surah,first,verse.ayah()));first=verse.ayah()+1;length=0;}
        }
        if(first<=surah.verses().size())parts.add(new Part(surah,first,surah.verses().size()));
        return parts;
    }
    /** Length of the basmala printed before the first ayah, or 0 where it is itself an ayah or absent. */
    static int basmalaLength(QuranText.Surah surah) {
        if(surah.number()==1||surah.number()==9)return 0;
        String text=surah.verses().getFirst().text();int end=-1;
        for(int word=0;word<4;word++){end=text.indexOf(' ',end+1);if(end<0)return 0;}
        return I18n.normalize(text.substring(0,end)).replace('ٱ','ا').startsWith("بسم الله الرحم")?end:0;
    }
    static String number(int ayah) {
        var digits=new StringBuilder("\u06DD");
        for(char digit:Integer.toString(ayah).toCharArray())digits.append((char)('٠'+digit-'0'));
        return digits.toString();
    }

    /** Text that takes part in a line as one unit, with the height of the text around it. */
    private static final class Whole extends Region {
        private final Text text;
        Whole(Text text){this.text=text;text.setTextOrigin(VPos.TOP);getChildren().add(text);setMinSize(USE_PREF_SIZE,USE_PREF_SIZE);setSnapToPixel(false);}
        @Override public double getBaselineOffset(){return text.getBaselineOffset();}
        @Override protected double computePrefWidth(double height){return text.getLayoutBounds().getWidth();}
        @Override protected double computePrefHeight(double width){return text.getLayoutBounds().getHeight();}
        @Override protected void layoutChildren(){text.relocate(0,0);}
    }
    MushafSection() {
        setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);setMinWidth(0);
        flow.setTextAlignment(TextAlignment.JUSTIFY);
        basmala.getStyleClass().add("mushaf-basmala");basmala.setAlignment(Pos.CENTER);
        marks.setMouseTransparent(true);hover.setMouseTransparent(true);
        getChildren().addAll(hover,marks,basmala,flow);
    }
    void show(Part value,double size) {
        show(value,size,QuranFont.DEFAULT);
    }
    void show(Part value,double size,QuranFont face) {
        if(value.equals(part)&&size==fontSize&&face==fontFace)return;
        fontFace=face;
        part=value;fontSize=size;hovered=0;chosen.clear();heard.clear();pointed.clear();
        var font=face.font(size);
        flow.getChildren().clear();texts.clear();numbers.clear();
        int skip=value.first()==1?basmalaLength(value.surah()):0;
        basmala.setText(skip>0?value.surah().verses().getFirst().text().substring(0,skip):"");basmala.setFont(font);
        // The font size of the window would otherwise replace the one set in code.
        basmala.setStyle(face.css()+"-fx-font-size: "+size+"px;");
        LayoutSupport.shown(basmala,skip>0);
        for(int ayah=value.first();ayah<=value.last();ayah++) {
            String content=value.surah().verses().get(ayah-1).text();
            if(ayah==1&&skip>0)content=content.substring(skip+1);
            var text=new Text(content+" ");text.setFont(font);text.getStyleClass().add("mushaf-text");
            // A separate node, so a line can never break between the ornament and its digits.
            var number=new Text(number(ayah));number.setFont(font);number.getStyleClass().add("mushaf-number");
            var space=new Text(" ");space.setFont(font);
            flow.getChildren().addAll(text,new Whole(number),space);texts.put(ayah,text);numbers.put(ayah,number);
        }
        style();requestLayout();
    }
    void state(int selected,int reciting,Set<Integer> bookmarks) {
        this.selected=selected;this.reciting=reciting;this.bookmarks=bookmarks;style();paint(true);
    }
    private void style() {
        texts.forEach((ayah,text)->toggle(text.getStyleClass(),"on",ayah==selected));
        numbers.forEach((ayah,number)->{
            toggle(number.getStyleClass(),"on",ayah==selected);
            toggle(number.getStyleClass(),"bookmarked",bookmarks.contains(ayah));
        });
    }
    static void toggle(List<String> classes,String name,boolean value) {
        if(!value)classes.remove(name);else if(!classes.contains(name))classes.add(name);
    }
    void hover(int ayah){if(hovered!=ayah){hovered=ayah;paint(true);}}
    /** The ayah at a point of this section: the first one that ends beyond it. */
    int ayahAt(double x,double y) {
        double across=x-flow.getLayoutX(),down=y-flow.getLayoutY(),height=lineHeight();
        for(int ayah=part.first();ayah<part.last();ayah++) {
            double top=place(ayah).getMinY();
            if(down<top||down<top+height&&across<=end(ayah)+GAP)return ayah;
        }
        return part.last();
    }
    boolean contains(int ayah){return part!=null&&ayah>=part.first()&&ayah<=part.last();}
    Part part(){return part;}
    /** Top of an ayah within this section, once laid out. */
    double top(int ayah) {
        if(ayah==part.first())return 0;
        return flow.getLayoutY()+texts.get(ayah).getBoundsInParent().getMinY();
    }
    // JavaFX reports the place of a character without the space added to justify its line, so
    // everything is measured from the ayah numbers, which are nodes of their own.
    private Bounds place(int ayah){return numbers.get(ayah).getParent().getBoundsInParent();}
    private double lineHeight(){return Math.max(1,numbers.get(part.first()).getLayoutBounds().getHeight());}
    /** Where an ayah ends on its last line, counted from the right like all positions below. */
    private double end(int ayah){return flow.getWidth()-place(ayah).getMinX();}
    /** One box for each line an ayah takes up. */
    private List<Rectangle2D> lines(int ayah) {
        if(!contains(ayah))return List.of();
        double height=lineHeight(),first=texts.get(ayah).getBoundsInParent().getMinY(),last=place(ayah).getMinY();
        // Lines are full width, except where the ayah shares one with its neighbours.
        double start=ayah>part.first()&&Math.abs(place(ayah-1).getMinY()-first)<height/2?end(ayah-1)+GAP:-EDGE;
        int count=(int)Math.round((last-first)/height)+1;var lines=new ArrayList<Rectangle2D>();
        for(int i=0;i<count;i++) {
            double left=i==0?start:-EDGE,right=i==count-1?end(ayah)+GAP/2:flow.getWidth()+EDGE;
            lines.add(new Rectangle2D(left,first+i*height+height*.12,Math.max(1,right-left),height*.78));
        }
        return lines;
    }
    /** Moving from one ayah to another is animated; a new layout is not. */
    private void paint(boolean moving) {
        if(part==null||flow.getWidth()<=0)return;
        heard.show(reciting==selected?List.of():lines(reciting),moving);
        chosen.show(lines(selected),moving);
        pointed.show(hovered==selected||hovered==reciting?List.of():lines(hovered),moving);
    }
    @Override public Orientation getContentBias(){return Orientation.HORIZONTAL;}
    @Override protected double computePrefWidth(double height){return 600;}
    @Override protected double computeMinWidth(double height){return 120;}
    @Override protected double computePrefHeight(double width) {
        double inner=Math.max(1,(width>0?width:600)-2*SIDE);
        return Math.ceil((basmala.isManaged()?basmala.prefHeight(-1):0)+flow.prefHeight(inner));
    }
    @Override protected void layoutChildren() {
        double inner=Math.max(1,getWidth()-2*SIDE),top=0;
        if(basmala.isManaged()){top=basmala.prefHeight(-1);basmala.resizeRelocate(SIDE,0,inner,top);}
        flow.resizeRelocate(SIDE,top,inner,Math.ceil(flow.prefHeight(inner)));flow.layout();
        for(var layer:List.of(hover,marks))layer.resizeRelocate(SIDE,top,inner,flow.getHeight());
        paint(false);
    }
}
