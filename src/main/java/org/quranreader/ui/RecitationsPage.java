package org.quranreader.ui;

import java.util.*;
import java.util.function.Function;
import javafx.geometry.*;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import org.quranreader.data.QuranText;
import org.quranreader.model.*;

/** Reciters on one page and, facing them, the chosen recitation as 114 squares to download or open. */
public final class RecitationsPage extends Spread implements DownloadsView {
    public interface Actions extends DownloadsPane.Actions {void open(int surah);}
    private static final Set<String> BUSY=Set.of("downloading","queued","verifying");
    private final I18n i18n;
    private final QuranText quran;
    private final Map<String,Download> downloads;
    private final Actions actions;
    private final Function<Recitation,String> names;
    private final ReciterPicker picker;
    private final Label name=heading(""),summary=new Label();
    private final Button all;
    private final List<Square> squares=new ArrayList<>();
    private Recitation recitation;
    private final Map<Integer,String> statuses=new HashMap<>();

    public RecitationsPage(I18n i18n,QuranText quran,Map<String,Download> downloads,Function<Recitation,String> names,
                           ReciterPicker picker,Node quality,Actions actions) {
        super(i18n.text("reciterOptions"),i18n.text("library"),.45);
        this.i18n=i18n;this.quran=quran;this.downloads=downloads;this.names=names;this.picker=picker;this.actions=actions;
        picker.setPadding(Insets.EMPTY);VBox.setVgrow(picker,Priority.ALWAYS);
        first.getChildren().addAll(heading(i18n.text("navRecitations")),picker);first.setSpacing(8);
        name.setId("recitation-name");summary.setId("download-summary");summary.setWrapText(true);summary.getStyleClass().add("muted");
        all=new Button(i18n.text("downloadAll"));all.setId("download-all");all.getStyleClass().add("gold");all.setOnAction(e->actions.all());
        var pause=new Button(i18n.text("pauseAll"));pause.setOnAction(e->actions.pauseAll());
        var hint=new Label(i18n.text("gridHint"));hint.setWrapText(true);hint.getStyleClass().add("muted");
        var grid=new TilePane(6,6);grid.setId("surah-grid");grid.setPrefColumns(1);
        for(var surah:quran.surahs()){var square=new Square(surah);squares.add(square);grid.getChildren().add(square);}
        var content=new VBox(12,name,summary,new FlowPane(8,8,all,pause,quality),hint,grid);content.setPadding(new Insets(0,10,16,0));
        second.getChildren().add(scroll(content));refresh();
    }
    private final class Square extends Button {
        private final QuranText.Surah surah;
        private final Tooltip tip=new Tooltip();
        private final MenuItem remove=new MenuItem(i18n.text("remove"));
        Square(QuranText.Surah surah) {
            super(Integer.toString(surah.number()));this.surah=surah;setTooltip(tip);
            getStyleClass().add("surah-square");setPrefSize(46,44);setMinSize(46,44);
            setOnAction(e->{
                var item=current(surah.number());
                if(item!=null&&item.ready())actions.open(surah.number());
                else if(item!=null&&BUSY.contains(item.status()))actions.pause(surah.number());
                else actions.download(surah.number());
            });
            remove.setOnAction(e->actions.remove(surah.number()));setContextMenu(new ContextMenu(remove));
        }
        void show() {
            var item=current(surah.number());boolean available=recitation!=null&&recitation.surahs().contains(surah.number());
            boolean busy=item!=null&&BUSY.contains(item.status());
            for(String state:new String[]{"ready","waiting","stopped","failed"})getStyleClass().remove(state);
            if(item!=null)getStyleClass().add(item.ready()?"ready":busy?"waiting":"failed".equals(item.status())?"failed":"stopped");
            double part=item==null||item.ready()?0:Math.max(0,item.progress())*100;
            // The square fills from the bottom as its file arrives.
            setStyle(part<=0?null:String.format(Locale.ROOT,"-fx-background-color: -leaf, linear-gradient(to top, -mark %.1f%%, -paper %.1f%%);-fx-text-fill: %s;",
                    part,part,part>50?"-mark-ink":"-ink"));
            String state=i18n.text(item!=null?item.status():available?"available":"unavailable");
            String size=item!=null&&item.total()>0?" · "+DownloadsPane.size(item.total()):"";
            String label=surah.number()+" · "+surah.name(i18n.arabic())+"\n"+state+size;
            tip.setText(label);setAccessibleText(label);setDisable(item==null&&!available);remove.setDisable(item==null);
        }
    }
    private Download current(int surah){return recitation==null?null:downloads.get(recitation.code()+":"+surah);}
    private void summarize() {
        if(recitation==null){name.setText(i18n.text("reciterOptions"));summary.setText(i18n.text("selectReciter"));all.setDisable(true);return;}
        all.setDisable(false);name.setText(names.apply(recitation));
        var mine=downloads.values().stream().filter(d->d.code().equals(recitation.code())).toList();
        long ready=mine.stream().filter(Download::ready).count(),waiting=mine.stream().filter(d->BUSY.contains(d.status())).count();
        long bytes=downloads.values().stream().filter(Download::ready).mapToLong(Download::bytes).sum();
        summary.setText(i18n.text("downloadedOf",ready,recitation.surahs().size())+(waiting>0?" · "+i18n.text("waitingCount",waiting):"")
                +" · "+i18n.text("stored",DownloadsPane.size(bytes)));
    }
    @Override public void focusSearch(){showFirstPage();picker.focusSearch();}
    @Override public void recitation(Recitation value){recitation=value;refresh();}
    @Override public void progress(Download changed) {
        if(recitation==null||!recitation.code().equals(changed.code()))return;
        squares.get(changed.surah()-1).show();
        // Byte progress changes only the square; summary counts depend on state transitions.
        if(!Objects.equals(statuses.put(changed.surah(),changed.status()),changed.status()))summarize();
    }
    @Override public void refresh(){
        statuses.clear();
        for(var square:squares){square.show();var item=current(square.surah.number());if(item!=null)statuses.put(item.surah(),item.status());}
        summarize();
    }
}
