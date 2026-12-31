package org.quranreader.ui;

import java.util.*;
import java.util.function.*;
import javafx.geometry.*;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import org.quranreader.data.*;

/** Bookmarks on one page, and what was listened to and read on the other. */
public final class LibraryPage extends Spread {
    public interface Actions {
        void open(int surah,int ayah);
        void listen(Store.Progress progress);
        void remove(Store.Bookmark bookmark);
        String reciter(String code);
        String date(long time);
    }
    private final I18n i18n;
    private final QuranText quran;
    private final Actions actions;
    private final ListView<Store.Bookmark> bookmarks=new ListView<>();
    private final ListView<Store.Progress> listening=new ListView<>();
    private final ListView<Store.Reading> readings=new ListView<>();

    public LibraryPage(I18n i18n,QuranText quran,Actions actions) {
        super(i18n.text("bookmarks"),i18n.text("history"),.5);this.i18n=i18n;this.quran=quran;this.actions=actions;
        bookmarks.setId("bookmark-list");listening.setId("listening-list");readings.setId("reading-list");
        prepare(bookmarks,"noBookmarks",b->actions.open(b.surah(),b.ayah()));
        prepare(listening,"listenNone",actions::listen);prepare(readings,"noHistory",r->actions.open(r.surah(),r.ayah()));
        bookmarks.setCellFactory(view->{
            var where=new Label();where.getStyleClass().add("page-label");where.setMinWidth(0);
            var verse=new Label();verse.getStyleClass().add("saved-verse");verse.setWrapText(true);verse.setMinWidth(0);verse.setMaxWidth(Double.MAX_VALUE);
            verse.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
            var open=new Button(i18n.text("open"));var remove=new Button(i18n.text("duaRemove"));
            var content=new VBox(2,row(where,open,remove),verse);
            var cell=new WrappedCell<Store.Bookmark>(bookmarks,content){
                @Override protected void show(Store.Bookmark b) {
                    where.setText(title(b.surah())+" · "+i18n.text("ayah",b.ayah()));
                    verse.setText(quran.surah(b.surah()).verses().get(b.ayah()-1).text());setAccessibleText(where.getText());
                }
            };
            open.setOnAction(e->actions.open(cell.getItem().surah(),cell.getItem().ayah()));
            remove.setOnAction(e->actions.remove(cell.getItem()));return cell;
        });
        listening.setCellFactory(view->{
            var name=name();var state=muted();var reciter=muted();var bar=new ProgressBar();bar.setMaxWidth(Double.MAX_VALUE);
            var content=new VBox(4,row(name,state),bar,reciter);
            return new WrappedCell<Store.Progress>(listening,content){
                @Override protected void show(Store.Progress p) {
                    double part=p.duration()>0?Math.min(1,p.heard()/p.duration()):0;
                    name.setText(title(p.surah()));bar.setProgress(p.complete()?1:part);
                    state.setText(p.complete()?i18n.text("completed"):i18n.text("heard",(int)(part*100)));
                    reciter.setText(actions.reciter(p.code())+" · "+actions.date(p.updated()));setAccessibleText(name.getText()+" "+state.getText());
                }
            };
        });
        readings.setCellFactory(view->{
            var name=name();var state=muted();var when=muted();var bar=new ProgressBar();bar.setMaxWidth(Double.MAX_VALUE);
            var content=new VBox(4,row(name,state),bar,when);
            return new WrappedCell<Store.Reading>(readings,content){
                @Override protected void show(Store.Reading r) {
                    int count=quran.surah(r.surah()).verses().size();name.setText(title(r.surah()));
                    bar.setProgress(r.complete()?1:(double)r.ayah()/count);
                    state.setText(r.complete()?i18n.text("readDone"):i18n.text("ayahOf",r.ayah(),count));
                    when.setText(actions.date(r.updated()));setAccessibleText(name.getText()+" "+state.getText());
                }
            };
        });
        first.getChildren().addAll(heading(i18n.text("bookmarks")),bookmarks);
        var privacy=muted();privacy.setText(i18n.text("privacy"));privacy.setWrapText(true);privacy.setMinHeight(Region.USE_PREF_SIZE);
        second.getChildren().addAll(heading(i18n.text("readingHistory")),readings,heading(i18n.text("listeningHistory")),listening,privacy);second.setSpacing(4);
    }
    private String title(int surah){return i18n.text("surahTitle",quran.surah(surah).name(i18n.arabic()));}
    private static Label name(){var label=new Label();label.getStyleClass().add("row-title");label.setMinWidth(0);return label;}
    private static Label muted(){var label=new Label();label.getStyleClass().add("muted");return label;}
    private static HBox row(Label first,Region... rest) {
        var gap=new Region();HBox.setHgrow(gap,Priority.ALWAYS);var row=new HBox(8,first,gap);row.setAlignment(Pos.CENTER_LEFT);
        for(var node:rest){node.setMinWidth(Region.USE_PREF_SIZE);row.getChildren().add(node);}return row;
    }
    private <T> void prepare(ListView<T> list,String empty,Consumer<T> open) {
        list.getStyleClass().add("saved-list");list.setMinHeight(0);VBox.setVgrow(list,Priority.ALWAYS);
        var placeholder=new Label(i18n.text(empty));placeholder.setWrapText(true);list.setPlaceholder(placeholder);
        list.setOnMouseClicked(e->{if(e.getClickCount()==2&&e.getButton()==MouseButton.PRIMARY)open(list,open);});
        list.setOnKeyPressed(e->{if(e.getCode()==KeyCode.ENTER){open(list,open);e.consume();}});
    }
    private static <T> void open(ListView<T> list,Consumer<T> open){var item=list.getSelectionModel().getSelectedItem();if(item!=null)open.accept(item);}
    public void update(List<Store.Progress> history,List<Store.Reading> read,List<Store.Bookmark> saved) {
        listening.getItems().setAll(history);readings.getItems().setAll(read);bookmarks.getItems().setAll(saved);
    }
}
