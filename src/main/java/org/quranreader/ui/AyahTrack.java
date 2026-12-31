package org.quranreader.ui;

import java.util.function.*;
import javafx.scene.AccessibleRole;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Tooltip;
import javafx.scene.input.*;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;

/** A seek bar with one segment per ayah, always running left to right like the transport buttons. */
final class AyahTrack extends Region {
    interface Listener {void chosen(int segment,double fraction);}
    private static final Color REST=Color.web("#3c6e4c"),DONE=Color.web("#ffcb5e");
    private final Canvas canvas=new Canvas();
    private final Tooltip tooltip=new Tooltip();
    private int count=1,current=1;
    private double fraction;

    AyahTrack(String name,IntFunction<String> label,Listener listener,IntConsumer step) {
        getStyleClass().add("ayah-track");setMinSize(0,24);setPrefHeight(24);setFocusTraversable(true);
        setNodeOrientation(javafx.geometry.NodeOrientation.LEFT_TO_RIGHT);
        setAccessibleRole(AccessibleRole.SLIDER);setAccessibleText(name);
        getChildren().add(canvas);canvas.setMouseTransparent(true);
        setOnMouseMoved(e->{tooltip.setText(label.apply(segment(e.getX())));});Tooltip.install(this,tooltip);
        setOnMouseClicked(e->{
            if(e.getButton()!=MouseButton.PRIMARY)return;
            requestFocus();int segment=segment(e.getX());double size=getWidth()/count;
            listener.chosen(segment,Math.clamp(e.getX()/size-(segment-1),0,1));
        });
        setOnKeyPressed(e->{
            if(e.getCode()==KeyCode.LEFT)step.accept(-1);else if(e.getCode()==KeyCode.RIGHT)step.accept(1);else return;
            e.consume();
        });
    }
    private int segment(double x){return Math.clamp((long)Math.floor(x/getWidth()*count)+1,1,count);}
    /** Segments before the current one are complete; the current one is filled by the fraction. */
    void show(int count,int current,double fraction) {
        if(this.count==count&&this.current==current&&Math.abs(this.fraction-fraction)<.0005)return;
        this.count=Math.max(1,count);this.current=current;this.fraction=fraction;draw();
    }
    @Override protected void layoutChildren(){canvas.setWidth(getWidth());canvas.setHeight(getHeight());draw();}
    private void draw() {
        var g=canvas.getGraphicsContext2D();double width=canvas.getWidth(),size=width/count,top=(canvas.getHeight()-6)/2;
        g.clearRect(0,0,width,canvas.getHeight());
        double gap=size>=9?3:size>=3?1:0,arc=Math.min(6,size-gap);
        for(int i=1;i<=count;i++) {
            double x=(i-1)*size,length=size-gap;
            if(i>=current){g.setFill(REST);g.fillRoundRect(x,top,length,6,arc,arc);}
            double part=i<current?1:i==current?Math.clamp(fraction,0,1):0;
            if(part>0){g.setFill(DONE);g.fillRoundRect(x,top,length*part,6,arc,arc);}
        }
    }
}
