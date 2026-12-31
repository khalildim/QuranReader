package org.quranreader.ui;

import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.shape.Circle;

/** A ring of beads, one for each repetition; pressing the centre counts one. */
final class BeadCounter extends Button {
    private static final double SIZE=176,RADIUS=78;
    private final Label done=new Label(),of=new Label();
    private final Pane beads=new Pane();
    private int shown=-1,previousCount;
    BeadCounter() {
        getStyleClass().setAll("bead-counter");setId("adhkar-count");
        done.getStyleClass().add("bead-count");of.getStyleClass().add("bead-of");
        var centre=new VBox(0,done,of);centre.setAlignment(Pos.CENTER);centre.getStyleClass().add("bead-centre");
        centre.setMinSize(122,122);centre.setMaxSize(122,122);
        var face=new StackPane(new Circle(RADIUS),beads,centre);face.getStyleClass().add("bead-face");
        ((Circle)face.getChildren().getFirst()).getStyleClass().add("bead-string");
        face.setMinSize(SIZE,SIZE);face.setMaxSize(SIZE,SIZE);beads.setMinSize(SIZE,SIZE);beads.setMaxSize(SIZE,SIZE);
        setGraphic(face);setContentDisplay(ContentDisplay.GRAPHIC_ONLY);setMinSize(USE_PREF_SIZE,USE_PREF_SIZE);
        face.setNodeOrientation(javafx.geometry.NodeOrientation.LEFT_TO_RIGHT);
    }
    void show(int count,int total,String progress,String label) {
        if(shown!=total) {
            shown=total;previousCount=0;beads.getChildren().clear();double size=total>40?2.5:total>10?5:7.5;
            for(int i=0;i<total;i++) {
                double angle=2*Math.PI*i/total-Math.PI/2;
                var bead=new Circle(SIZE/2+RADIUS*Math.cos(angle),SIZE/2+RADIUS*Math.sin(angle),size);
                bead.getStyleClass().addAll("bead","left");beads.getChildren().add(bead);
            }
        }
        int bounded=Math.clamp(count,0,total);
        for(int i=Math.min(previousCount,bounded);i<Math.max(previousCount,bounded);i++)
            beads.getChildren().get(i).getStyleClass().setAll("bead",i<bounded?"done":"left");
        previousCount=bounded;
        done.setText(Integer.toString(count));of.setText(progress);setAccessibleText(label);
    }
}
