package org.quranreader.ui;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.util.StringConverter;

/** A page chooser keeps every page reachable when a full tab strip no longer fits. */
public final class AdaptiveTabs extends BorderPane {
    private final TabPane tabs;
    private Tab displayedTab;
    private Node displayedContent;
    private boolean compact;

    public AdaptiveTabs(TabPane tabs,I18n i18n) {
        this.tabs=tabs;
        setMinSize(0,0);setCenter(tabs);tabs.setMinSize(0,0);
        var pages=new ComboBox<Tab>(tabs.getTabs());pages.setId("page-choice");
        pages.setMaxWidth(Double.MAX_VALUE);pages.setAccessibleText(i18n.text("page"));
        pages.setConverter(new StringConverter<>() {
            public String toString(Tab tab){return tab==null?"":tab.getText();}
            public Tab fromString(String value){return null;}
        });
        pages.setValue(tabs.getSelectionModel().getSelectedItem());
        pages.valueProperty().addListener((o,old,value)->{if(value!=null)tabs.getSelectionModel().select(value);});
        tabs.getSelectionModel().selectedItemProperty().addListener((o,old,value)->{
            pages.setValue(value);if(compact)displayPage();
        });
        var bar=new HBox(10,new Label(i18n.text("page")),pages);bar.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        HBox.setHgrow(pages,Priority.ALWAYS);bar.setPadding(new Insets(6,12,6,12));setTop(bar);
        Runnable resize=()->{
            boolean nextCompact=getWidth()<1000;
            LayoutSupport.shown(bar,nextCompact);
            if(compact!=nextCompact){compact=nextCompact;displayPage();}
        };
        widthProperty().addListener((o,old,value)->resize.run());resize.run();
    }

    private void displayPage() {
        // Keep the actual page instance (and its state) when switching navigation.
        // Removing the tab strip entirely avoids stale skin heights after resizing.
        setCenter(null);
        if(displayedTab!=null){
            displayedTab.setContent(displayedContent);displayedTab=null;displayedContent=null;
        }
        if(compact){
            displayedTab=tabs.getSelectionModel().getSelectedItem();
            if(displayedTab!=null){
                displayedContent=displayedTab.getContent();displayedTab.setContent(null);setCenter(displayedContent);
            }
        }else setCenter(tabs);
    }
}
