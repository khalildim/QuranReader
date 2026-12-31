package org.quranreader.ui;

import java.util.*;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

/** The highlight behind an ayah, one box a line. It glides to the next ayah instead of jumping there. */
final class AyahMark {
    private static final Duration TIME=Duration.millis(420);
    private static final Interpolator EASE=Interpolator.SPLINE(.4,0,.15,1);
    private final Pane layer;
    private final String style;
    private final List<Rectangle> boxes=new ArrayList<>();
    private List<Rectangle2D> target=List.of();
    private Timeline motion;

    AyahMark(Pane layer,String style){this.layer=layer;this.style=style;}
    void clear(){show(List.of(),false);}
    void show(List<Rectangle2D> lines,boolean moving) {
        // Repeated layouts of the same ayah must not cut a running movement short.
        if(lines.equals(target))return;
        target=List.copyOf(lines);
        if(motion!=null){motion.stop();motion=null;}
        // The preference may be changed while the app runs.
        boolean still=!moving||Platform.getPreferences().isReducedMotion();
        int before=boxes.size();var origin=before==0?null:boxes.getLast();
        while(boxes.size()<lines.size()) {
            var line=lines.get(boxes.size());var box=box();
            // Further lines unfold from the last one of the ayah before; a first highlight fades in where it belongs.
            if(origin==null)set(box,line);
            else set(box,new Rectangle2D(origin.getX(),origin.getY(),origin.getWidth(),origin.getHeight()));
            box.setOpacity(0);boxes.add(box);layer.getChildren().add(box);
        }
        if(still) {
            while(boxes.size()>lines.size())layer.getChildren().remove(boxes.removeLast());
            for(int i=0;i<lines.size();i++){set(boxes.get(i),lines.get(i));boxes.get(i).setOpacity(1);}
            return;
        }
        var values=new ArrayList<KeyValue>();
        for(int i=0;i<boxes.size();i++) {
            var box=boxes.get(i);boolean stays=i<lines.size();
            values.add(new KeyValue(box.opacityProperty(),stays?1:0,EASE));
            if(lines.isEmpty())continue;
            var line=lines.get(Math.min(i,lines.size()-1));
            values.add(new KeyValue(box.xProperty(),line.getMinX(),EASE));values.add(new KeyValue(box.yProperty(),line.getMinY(),EASE));
            values.add(new KeyValue(box.widthProperty(),line.getWidth(),EASE));values.add(new KeyValue(box.heightProperty(),line.getHeight(),EASE));
        }
        int count=lines.size();
        motion=new Timeline(new KeyFrame(TIME,e->{while(boxes.size()>count)layer.getChildren().remove(boxes.removeLast());},values.toArray(KeyValue[]::new)));
        motion.play();
    }
    private Rectangle box() {
        // Unmanaged, so its movement never asks the page for a new layout.
        var box=new Rectangle();box.setManaged(false);box.setArcWidth(14);box.setArcHeight(14);
        box.setFill(null);box.getStyleClass().addAll("ayah-mark",style);return box;
    }
    private static void set(Rectangle box,Rectangle2D line){box.setX(line.getMinX());box.setY(line.getMinY());box.setWidth(line.getWidth());box.setHeight(line.getHeight());}
}
