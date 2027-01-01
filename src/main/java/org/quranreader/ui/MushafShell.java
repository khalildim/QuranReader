package org.quranreader.ui;

import java.util.*;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.property.StringProperty;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.scene.transform.Transform;
import javafx.util.Duration;

/** The window of the mushaf design: menu, surah index beside the text, facing pages and the player bar. */
public final class MushafShell extends StackPane {
    private static final double TILE=88;
    private final Label toast=new Label();
    private final PauseTransition fade=new PauseTransition(Duration.seconds(3));

    private final Pane cover=new Pane();
    private Region panel;
    private Node anchor;
    private final Node bar;

    /** Pages are keyed by the names used for the application's current page. */
    public MushafShell(I18n i18n,StringProperty page,Region index,SequencedMap<String,Node> pages,Node bar,Node... tools) {
        this.bar=bar;setMinSize(0,0);
        var brand=new Label(i18n.text("app"));brand.getStyleClass().add("mushaf-brand");brand.setMinWidth(Region.USE_PREF_SIZE);
        var menu=new HBox(4);menu.setId("menu");menu.setAlignment(Pos.CENTER);menu.setAccessibleText(i18n.text("page"));
        var group=new ToggleGroup();
        var body=new StackPane();body.setMinSize(0,0);HBox.setHgrow(body,Priority.ALWAYS);
        pages.forEach((key,node)->{
            var item=new ToggleButton(i18n.text("nav."+key));item.setId("nav-"+key);item.setUserData(key);item.setToggleGroup(group);item.setMinWidth(Region.USE_PREF_SIZE);
            menu.getChildren().add(item);body.getChildren().add(node);
        });
        // The current page stays marked when its own button is pressed again.
        group.selectedToggleProperty().addListener((o,old,value)->{if(value==null)group.selectToggle(old);else page.set((String)value.getUserData());});
        var main=new HBox(18,index,body);main.setPadding(new Insets(4,20,16,20));main.setMinSize(0,0);
        Runnable show=()->{
            pages.forEach((key,node)->LayoutSupport.shown(node,key.equals(page.get())));
            LayoutSupport.shown(index,page.get().equals("read"));
            for(var item:group.getToggles())if(item.getUserData().equals(page.get()))group.selectToggle(item);
        };
        page.addListener((o,old,value)->show.run());show.run();
        var extra=new HBox(4,tools);extra.setAlignment(Pos.CENTER);
        for(var tool:tools)if(tool instanceof Region region)region.setMinWidth(Region.USE_PREF_SIZE);
        var header=new HBox(18,brand,menu,extra);header.setAlignment(Pos.CENTER);header.getStyleClass().add("mushaf-header");
        var frame=new BorderPane(main,header,null,bar,null);frame.setMinSize(0,0);
        var lattice=new Region();lattice.setMouseTransparent(true);lattice.setBackground(lattice(TILE,1));
        toast.setId("notice");toast.getStyleClass().add("toast");toast.setWrapText(true);toast.setMaxWidth(560);toast.setVisible(false);toast.setMouseTransparent(true);
        StackPane.setAlignment(toast,Pos.TOP_CENTER);StackPane.setMargin(toast,new Insets(64,20,0,20));
        fade.setOnFinished(e->toast.setVisible(false));
        // Pressing anywhere outside an open panel closes it, without also using what lies below.
        cover.setVisible(false);cover.setPickOnBounds(true);
        cover.addEventFilter(MouseEvent.MOUSE_PRESSED,e->{if(e.getTarget()==cover){closePanel();e.consume();}});
        cover.addEventFilter(KeyEvent.KEY_PRESSED,e->{if(e.getCode()==KeyCode.ESCAPE){closePanel();e.consume();}});
        layoutBoundsProperty().addListener((o,old,value)->Platform.runLater(this::placePanel));
        page.addListener((o,old,value)->closePanel());
        getChildren().addAll(lattice,frame,cover,toast);Glide.install(this);
        Runnable resize=()->index.setPrefWidth(getWidth()<1150?205:250);
        widthProperty().addListener((o,old,value)->resize.run());resize.run();
    }
    /** Opens a panel just above a control of the player bar. */
    public void openPanel(Region value,Node above) {
        panel=value;anchor=above;cover.getChildren().setAll(value);cover.setVisible(true);
        applyCss();layout();placePanel();
    }
    /** The keyboard returns to the control that opened the panel. */
    public void closePanel() {
        if(panel==null)return;
        boolean focused=getScene()!=null&&inside(getScene().getFocusOwner());var opener=anchor;
        panel=null;anchor=null;cover.setVisible(false);cover.getChildren().clear();
        if(focused)opener.requestFocus();
    }
    private boolean inside(Node node){for(;node!=null;node=node.getParent())if(node==cover)return true;return false;}
    private void placePanel() {
        if(panel==null)return;
        var spot=cover.sceneToLocal(anchor.localToScene(anchor.getBoundsInLocal()));
        double width=Math.min(420,getWidth()-24),bottom=cover.sceneToLocal(bar.localToScene(0,0)).getY()-8,height=Math.min(480,bottom-64);
        // Local coordinates already follow the reading direction, so the panel starts where the control does.
        panel.resizeRelocate(Math.clamp(spot.getMinX()-12,12,Math.max(12,getWidth()-width-12)),bottom-height,width,height);
    }
    public void say(String text){toast.setText(text);toast.setVisible(true);fade.playFromStart();}
    /** A quiet eight-pointed star pattern, drawn once and repeated; both sizes are in pixels on the screen. */
    static Background lattice(double size,double line) {
        double scale=size/TILE;
        var star=new SVGPath();
        star.setContent("M44 8l10.5 25.5 25.5 10.5-25.5 10.5L44 80 33.5 54.500 8 44l25.500-10.500zM18.500 18.500h51v51h-51zM0 0l18.500 18.500M88 0L69.500 18.500M0 88l18.500-18.500M88 88L69.500 69.500");
        star.setFill(null);star.setStroke(Color.web("#8fd19c",.17));star.setStrokeWidth(line/scale);
        var tile=new Pane(star);tile.setPrefSize(TILE,TILE);tile.resize(TILE,TILE);new Scene(tile,TILE,TILE,Color.TRANSPARENT);
        tile.setBackground(null);
        var options=new SnapshotParameters();options.setFill(Color.TRANSPARENT);options.setTransform(Transform.scale(2*scale,2*scale));options.setViewport(new Rectangle2D(0,0,size*2,size*2));
        Image image=tile.snapshot(options,null);
        return new Background(new BackgroundImage(image,BackgroundRepeat.REPEAT,BackgroundRepeat.REPEAT,BackgroundPosition.DEFAULT,
                new BackgroundSize(size,size,false,false,false,false)));
    }
}
