package org.quranreader.ui;

import javafx.scene.control.*;
import javafx.scene.layout.Region;

/** A list cell whose height follows its wrapped content, so long Arabic text never scrolls sideways. */
public abstract class WrappedCell<T> extends ListCell<T> {
    private final Region content;
    protected WrappedCell(ListView<T> list,Region content){this(list,content,24);}
    /** The margin covers the scroll bar and any padding of the list itself. */
    protected WrappedCell(ListView<T> list,Region content,double margin) {
        this.content=content;setMinWidth(0);
        prefWidthProperty().bind(list.widthProperty().subtract(margin));
        content.setMinWidth(0);content.setMaxWidth(Double.MAX_VALUE);
        setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
    }
    protected abstract void show(T item);
    protected double contentWidth(double available){return available;}
    @Override protected void updateItem(T item,boolean empty) {
        super.updateItem(item,empty);
        if(empty||item==null){setGraphic(null);setAccessibleText(null);return;}
        show(item);setGraphic(content);
    }
    @Override protected double computePrefHeight(double width) {
        if(isEmpty()||getGraphic()==null)return super.computePrefHeight(width);
        double insets=getInsets().getLeft()+getInsets().getRight();
        double cell=width>0?width:getWidth()>0?getWidth():prefWidth(-1);
        return Math.ceil(content.prefHeight(contentWidth(Math.max(120,cell-insets))))+getInsets().getTop()+getInsets().getBottom();
    }
    @Override protected void layoutChildren() {
        if(getGraphic()==null){super.layoutChildren();return;}
        var in=getInsets();double available=getWidth()-in.getLeft()-in.getRight();
        double width=Math.min(available,contentWidth(available));
        content.resizeRelocate(in.getLeft()+(available-width)/2,in.getTop(),width,getHeight()-in.getTop()-in.getBottom());
    }
}
