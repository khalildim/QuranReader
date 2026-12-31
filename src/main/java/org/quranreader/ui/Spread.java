package org.quranreader.ui;

import javafx.geometry.*;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** Two facing pages in a gold frame. A narrow window shows one page at a time with a switch above it. */
public class Spread extends BorderPane {
    private static final double COMPACT=800;
    protected final VBox first=new VBox(),second=new VBox();
    private final Region spine=new Region();
    private final ToggleButton showFirst,showSecond;
    private final HBox choice;
    private final double ratio;
    private final Pane pages=new Pane(){
        @Override protected void layoutChildren() {
            double width=getWidth(),height=getHeight();
            if(!spine.isVisible()){(first.isVisible()?first:second).resizeRelocate(0,0,width,height);return;}
            double gutter=30,left=Math.floor((width-gutter)*ratio);
            first.resizeRelocate(0,0,left,height);spine.resizeRelocate(left,0,gutter,height);
            second.resizeRelocate(left+gutter,0,width-gutter-left,height);
        }
    };
    /** The share is the width given to the first page. */
    protected Spread(String firstName,String secondName,double share) {
        ratio=share;getStyleClass().add("spread");setMinSize(0,0);pages.setMinSize(0,0);
        first.getStyleClass().add("mushaf-sheet");second.getStyleClass().add("mushaf-sheet");spine.getStyleClass().add("spine");
        for(var page:new Region[]{first,second}){page.setMinSize(0,0);page.setManaged(false);}spine.setManaged(false);spine.setMouseTransparent(true);
        pages.getChildren().addAll(first,second,spine);
        var group=new ToggleGroup();showFirst=new ToggleButton(firstName);showSecond=new ToggleButton(secondName);
        for(var button:new ToggleButton[]{showFirst,showSecond}) {
            button.setToggleGroup(group);button.setMaxWidth(Double.MAX_VALUE);HBox.setHgrow(button,Priority.ALWAYS);
        }
        showFirst.setSelected(true);showFirst.setId("page-first");showSecond.setId("page-second");
        // One page is always shown, so choosing the current one again must not clear it.
        group.selectedToggleProperty().addListener((o,old,value)->{if(value==null)group.selectToggle(old);else arrange();});
        choice=new HBox(6,showFirst,showSecond);choice.getStyleClass().add("page-choice");choice.setPadding(new Insets(10,14,0,14));
        setTop(choice);setCenter(pages);
        widthProperty().addListener((o,old,value)->arrange());arrange();
    }
    private void arrange() {
        boolean compact=getWidth()<COMPACT;
        LayoutSupport.shown(choice,compact);spine.setVisible(!compact);
        first.setVisible(!compact||showFirst.isSelected());second.setVisible(!compact||showSecond.isSelected());
        pages.requestLayout();
    }
    protected void showFirstPage(){showFirst.setSelected(true);}
    static Label heading(String text) {
        var label=new Label(text);label.getStyleClass().add("page-heading");label.setWrapText(true);label.setMinWidth(0);return label;
    }
    static ScrollPane scroll(Node content) {
        var scroll=new ScrollPane(content);scroll.setFitToWidth(true);scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setMinSize(0,0);VBox.setVgrow(scroll,Priority.ALWAYS);return scroll;
    }
}
