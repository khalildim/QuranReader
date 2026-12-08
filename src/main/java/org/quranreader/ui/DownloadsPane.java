package org.quranreader.ui;

import java.util.Map;
import java.util.function.*;
import javafx.geometry.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import org.quranreader.data.QuranText;
import org.quranreader.model.*;

public final class DownloadsPane extends BorderPane {
    public interface Actions {void download(int surah);void pause(int surah);void remove(int surah);void all();void pauseAll();}
    private final ListView<QuranText.Surah> list=new ListView<>();
    private final Label summary=new Label();
    private final I18n i18n;
    private final Map<String,Download> downloads;
    private Recitation recitation;
    public DownloadsPane(I18n i18n,QuranText quran,Map<String,Download> downloads,Actions actions){
        this.i18n=i18n;this.downloads=downloads;
        list.getItems().setAll(quran.surahs());list.setFixedCellSize(105);list.setId("downloads-list");
        list.setCellFactory(v -> new ListCell<>(){
            @Override protected void updateItem(QuranText.Surah surah,boolean empty){
                super.updateItem(surah,empty);
                if(empty||surah==null){setGraphic(null);return;}
                Download item=recitation==null?null:downloads.get(recitation.code()+":"+surah.number());
                boolean available=recitation!=null&&recitation.surahs().contains(surah.number());
                String status=item==null?i18n.text(available?"available":"unavailable"):i18n.text(item.status());
                Label title=new Label(surah.number()+" · "+surah.name(i18n.arabic()));title.getStyleClass().add("row-title");
                Label detail=new Label(status+(item!=null&&item.total()>0?" · "+size(item.bytes())+" / "+size(item.total()):""));
                detail.getStyleClass().add("muted");
                if(item!=null&&!item.error().isBlank())detail.setTooltip(new Tooltip(item.error()));
                VBox info=new VBox(7,title,detail);info.setMaxWidth(Double.MAX_VALUE);HBox.setHgrow(info,Priority.ALWAYS);
                if(item!=null&&("downloading".equals(item.status())||"queued".equals(item.status()))){
                    ProgressBar bar=new ProgressBar(item.progress());bar.setMaxWidth(350);info.getChildren().add(bar);
                }
                boolean busy=item!=null&&java.util.Set.of("downloading","queued","verifying").contains(item.status());
                String key=item==null?"download":item.ready()?"remove":busy?"pause":"resume";
                Button action=new Button(i18n.text(key));action.setDisable(!available&&item==null);
                action.setOnAction(e -> {
                    if(item!=null&&item.ready())actions.remove(surah.number());
                    else if(busy)actions.pause(surah.number());else actions.download(surah.number());
                });
                HBox row=new HBox(16,info,action);row.setAlignment(Pos.CENTER_LEFT);row.setPadding(new Insets(8,16,8,16));
                if(item!=null&&!item.ready()){
                    Button remove=new Button("×");remove.setAccessibleText(i18n.text("remove"));
                    remove.setOnAction(e -> actions.remove(surah.number()));row.getChildren().add(remove);
                }
                setGraphic(row);setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            }
        });
        Button all=new Button(i18n.text("downloadAll"));all.getStyleClass().add("primary");all.setOnAction(e -> actions.all());
        Button pause=new Button(i18n.text("pauseAll"));pause.setOnAction(e -> actions.pauseAll());
        Label note=new Label(i18n.text("qualityNote"));note.setWrapText(true);note.getStyleClass().add("muted");
        VBox top=new VBox(10,new FlowPane(12,8,all,pause),note,summary);top.setPadding(new Insets(20));
        setTop(top);setCenter(list);refresh();
    }
    public void recitation(Recitation value){recitation=value;refresh();}
    public void refresh(){
        summary.setText(i18n.text("stored",size(downloads.values().stream().filter(Download::ready).mapToLong(Download::bytes).sum())));
        list.refresh();
    }
    public static String size(long bytes){
        if(bytes<0)return "—";
        return bytes>=1_000_000_000?"%.2f GB".formatted(bytes/1e9):"%.1f MB".formatted(bytes/1e6);
    }
}
