package org.quranreader.ui;

import javafx.geometry.*;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** An icon bar keeps every page one click away when a full tab strip no longer fits. */
public final class AdaptiveTabs extends BorderPane {
    private final TabPane tabs;
    private Tab displayedTab;
    private Node displayedContent;
    private boolean compact;

    /** A tab's user data names its icon. */
    public AdaptiveTabs(TabPane tabs,I18n i18n) {
        this.tabs=tabs;
        setMinSize(0,0);setCenter(tabs);tabs.setMinSize(0,0);
        var bar=new HBox();bar.setId("page-bar");bar.getStyleClass().add("page-bar");
        bar.setAccessibleText(i18n.text("page"));
        var group=new ToggleGroup();
        for(Tab tab:tabs.getTabs()) {
            var page=new ToggleButton(tab.getText(),Icons.of(String.valueOf(tab.getUserData())));
            page.setUserData(tab);page.setToggleGroup(group);page.setContentDisplay(ContentDisplay.TOP);
            page.setTooltip(new Tooltip(tab.getText()));page.setMinWidth(0);page.setPrefWidth(110);page.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(page,Priority.ALWAYS);
            page.setOnAction(e->{tabs.getSelectionModel().select(tab);mark(group);});
            bar.getChildren().add(page);
        }
        mark(group);
        tabs.getSelectionModel().selectedItemProperty().addListener((o,old,value)->{
            mark(group);if(compact)displayPage();
        });
        setTop(bar);
        Runnable resize=()->{
            boolean nextCompact=getWidth()<1000;
            LayoutSupport.shown(bar,nextCompact);
            if(compact!=nextCompact){compact=nextCompact;displayPage();}
        };
        widthProperty().addListener((o,old,value)->resize.run());resize.run();
    }

    private void mark(ToggleGroup group) {
        var selected=tabs.getSelectionModel().getSelectedItem();
        // Clicking the current page must not leave the bar without a selection.
        for(Toggle toggle:group.getToggles())if(toggle.getUserData()==selected)group.selectToggle(toggle);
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
