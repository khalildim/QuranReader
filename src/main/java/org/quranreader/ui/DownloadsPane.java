package org.quranreader.ui;

import java.util.*;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import org.quranreader.data.QuranText;
import org.quranreader.model.*;

public final class DownloadsPane extends BorderPane implements DownloadsView {
    public interface Actions {void download(int surah);void pause(int surah);void remove(int surah);void all();void pauseAll();}
    private static final Set<String> BUSY=Set.of("downloading","queued","verifying");
    private final ListView<QuranText.Surah> list=new ListView<>();
    private final FilteredList<QuranText.Surah> shown;
    private final Set<Row> rows=Collections.newSetFromMap(new WeakHashMap<>());
    private final TextField search=new TextField();
    private final CheckBox downloaded;
    private final Label summary=new Label();
    private final I18n i18n;
    private final Map<String,Download> downloads;
    private final Actions actions;
    private Recitation recitation;
    public DownloadsPane(I18n i18n,QuranText quran,Map<String,Download> downloads,Actions actions){
        this.i18n=i18n;this.downloads=downloads;this.actions=actions;
        shown=new FilteredList<>(FXCollections.observableArrayList(quran.surahs()));
        list.setItems(shown);list.setFixedCellSize(64);list.setId("downloads-list");list.setPlaceholder(new Label(i18n.text("noMatches")));
        list.setCellFactory(v -> {var row=new Row();rows.add(row);return row;});
        Button all=new Button(i18n.text("downloadAll"));all.getStyleClass().add("primary");all.setOnAction(e -> actions.all());
        Button pause=new Button(i18n.text("pauseAll"));pause.setOnAction(e -> actions.pauseAll());
        search.setId("downloads-search");search.setPromptText(i18n.text("search"));search.setPrefWidth(220);
        search.textProperty().addListener((o,old,value) -> filter());
        downloaded=new CheckBox(i18n.text("downloadedOnly"));downloaded.setId("downloads-only");downloaded.setOnAction(e -> filter());
        summary.getStyleClass().add("muted");
        FlowPane tools=new FlowPane(12,8,all,pause,search,downloaded,summary);tools.setPadding(new Insets(14,20,12,20));
        setTop(tools);setCenter(list);refresh();
    }
    private final class Row extends ListCell<QuranText.Surah> {
        private final Label title=new Label(),detail=new Label();
        private final ProgressBar bar=new ProgressBar();
        private final Button action=new Button(),remove=new Button("×");
        private final HBox row;
        private Runnable onAction=() -> {};
        Row(){
            title.getStyleClass().add("row-title");detail.getStyleClass().add("muted");
            VBox info=new VBox(2,title,detail);info.setAlignment(Pos.CENTER_LEFT);info.setMinWidth(0);HBox.setHgrow(info,Priority.ALWAYS);
            bar.setPrefWidth(160);action.setMinWidth(USE_PREF_SIZE);action.setOnAction(e -> onAction.run());
            Icons.label(remove,i18n.text("remove"));remove.setMinWidth(USE_PREF_SIZE);
            remove.setOnAction(e -> {if(getItem()!=null)actions.remove(getItem().number());});
            row=new HBox(12,info,bar,action,remove);row.setAlignment(Pos.CENTER_LEFT);
            setContentDisplay(ContentDisplay.GRAPHIC_ONLY);setPadding(new Insets(6,20,6,20));
        }
        @Override protected void updateItem(QuranText.Surah surah,boolean empty){super.updateItem(surah,empty);show();}
        /** Existing controls are updated in place, so progress never replaces a button being clicked. */
        void show(){
            var surah=getItem();
            if(isEmpty()||surah==null){setGraphic(null);return;}
            Download item=current(surah.number());
            boolean available=recitation!=null&&recitation.surahs().contains(surah.number());
            boolean busy=item!=null&&BUSY.contains(item.status());
            title.setText(surah.number()+" · "+surah.name(i18n.arabic()));
            detail.setText((item==null?i18n.text(available?"available":"unavailable"):i18n.text(item.status()))
                    +(item!=null&&item.total()>0?" · "+(item.ready()?size(item.total()):size(item.bytes())+" / "+size(item.total())):""));
            detail.setTooltip(item!=null&&!item.error().isBlank()?new Tooltip(item.error()):null);
            LayoutSupport.shown(bar,busy);bar.setProgress(busy?item.progress():0);
            action.setText(i18n.text(item==null?"download":item.ready()?"remove":busy?"pause":"resume"));
            action.setDisable(!available&&item==null);
            onAction=item!=null&&item.ready()?() -> actions.remove(surah.number())
                    :busy?() -> actions.pause(surah.number()):() -> actions.download(surah.number());
            LayoutSupport.shown(remove,item!=null&&!item.ready());
            if(getGraphic()!=row)setGraphic(row);
        }
    }
    private Download current(int surah){return recitation==null?null:downloads.get(recitation.code()+":"+surah);}
    private void filter(){
        String query=I18n.normalize(search.getText());boolean local=downloaded.isSelected();
        shown.setPredicate(s -> {
            var item=current(s.number());
            return (!local||item!=null&&item.ready())&&I18n.normalize(s.number()+" "+s.arabic()+" "+s.english()).contains(query);
        });
    }
    public void focusSearch(){search.requestFocus();search.selectAll();}
    public void recitation(Recitation value){recitation=value;refresh();}
    /** Progress arrives several times a second and concerns a single row. */
    public void progress(Download changed){
        if(recitation==null||!recitation.code().equals(changed.code()))return;
        rows.stream().filter(r -> r.getItem()!=null&&r.getItem().number()==changed.surah()).forEach(Row::show);
    }
    public void refresh(){
        summary.setText(i18n.text("stored",size(downloads.values().stream().filter(Download::ready).mapToLong(Download::bytes).sum())));
        filter();rows.forEach(Row::show);
    }
    public static String size(long bytes){
        if(bytes<0)return "—";
        return bytes>=1_000_000_000?"%.2f GB".formatted(bytes/1e9):"%.1f MB".formatted(bytes/1e6);
    }
}
