package org.quranreader.ui;

import java.util.List;
import java.util.function.*;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import org.quranreader.data.QuranText;

/** One searchable list of the surahs; those that can be heard offline carry a tick. */
final class SurahPicker extends VBox {
    private final TextField search=new TextField();
    private final ListView<QuranText.Surah> list=new ListView<>();
    private final FilteredList<QuranText.Surah> shown;
    private QuranText.Surah selected;

    SurahPicker(I18n i18n,List<QuranText.Surah> surahs,IntPredicate local,IntConsumer chosen) {
        super(10);
        shown=new FilteredList<>(FXCollections.observableArrayList(surahs));
        search.setId("widget-surah-search");search.setPromptText(i18n.text("search"));
        list.setId("widget-surah-list");list.setItems(shown);list.setPlaceholder(new Label(i18n.text("noMatches")));
        list.setCellFactory(view->new ListCell<>(){
            {setOnMouseClicked(e->{if(!isEmpty()&&e.getButton()==MouseButton.PRIMARY)chosen.accept(getItem().number());});}
            @Override protected void updateItem(QuranText.Surah item,boolean empty) {
                super.updateItem(item,empty);
                setText(empty||item==null?null:item.number()+"  "+item.name(i18n.arabic())+(local.test(item.number())?"  ✓":""));
            }
        });
        list.setOnKeyPressed(e->{
            var item=list.getSelectionModel().getSelectedItem();
            if(e.getCode()==KeyCode.ENTER&&item!=null){chosen.accept(item.number());e.consume();}
        });
        search.setOnKeyPressed(e->{
            if(e.getCode()==KeyCode.DOWN){list.requestFocus();list.getSelectionModel().selectFirst();e.consume();}
        });
        search.setOnAction(e->{if(shown.size()==1)chosen.accept(shown.getFirst().number());});
        search.textProperty().addListener((o,old,value)->{
            String query=I18n.normalize(value);
            shown.setPredicate(s->I18n.normalize(s.number()+" "+s.arabic()+" "+s.english()).contains(query));
            list.getSelectionModel().select(selected);
        });
        VBox.setVgrow(list,Priority.ALWAYS);getChildren().addAll(search,list);
    }
    void open(QuranText.Surah current) {
        selected=current;search.clear();list.refresh();list.getSelectionModel().select(current);
        list.scrollTo(Math.max(0,shown.indexOf(current)-2));search.requestFocus();
    }
}
