package org.quranreader.ui;

import java.util.*;
import java.util.function.*;
import javafx.collections.*;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.*;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import org.quranreader.model.*;

/** One searchable list of recitations, optionally limited to those with downloaded surahs. */
public final class ReciterPicker extends VBox {
    private final I18n i18n;
    private final TextField search=new TextField();
    private final CheckBox downloaded;
    private final ListView<Recitation> list=new ListView<>();
    private final ObservableList<Recitation> all=FXCollections.observableArrayList();
    private final FilteredList<Recitation> shown=new FilteredList<>(all);
    private final Label status=new Label();
    private final BiConsumer<Recitation,Boolean> chosen;
    private Map<String,Integer> counts=Map.of();
    private Recitation selected;

    public ReciterPicker(I18n i18n,Function<Recitation,String> name,BiConsumer<Recitation,Boolean> chosen,Runnable refresh) {
        super(10);this.i18n=i18n;this.chosen=chosen;setPadding(new Insets(12));
        search.setPromptText(i18n.text("searchReciter"));search.setId("reciter-search");HBox.setHgrow(search,Priority.ALWAYS);
        downloaded=new CheckBox(i18n.text("downloadedOnly"));downloaded.setId("reciter-downloaded");downloaded.setMinWidth(USE_PREF_SIZE);
        var filters=new HBox(12,search,downloaded);filters.setAlignment(Pos.CENTER_LEFT);
        list.setId("reciter-list");list.setItems(shown);list.setPlaceholder(new Label(i18n.text("noMatches")));
        list.setCellFactory(view->new ListCell<>(){
            {
                setOnMouseClicked(e->{if(!isEmpty()&&e.getButton()==MouseButton.PRIMARY)choose(getItem());});
            }
            @Override protected void updateItem(Recitation item,boolean empty){
                super.updateItem(item,empty);
                if(empty||item==null){setText(null);return;}
                int count=counts.getOrDefault(item.code(),0);
                setText(name.apply(item)+(count>0?"  ✓ "+i18n.text("localSurahCount",count):""));
            }
        });
        list.setOnKeyPressed(e->{if(e.getCode()==KeyCode.ENTER){choose(list.getSelectionModel().getSelectedItem());e.consume();}});
        search.setOnKeyPressed(e->{
            if(e.getCode()==KeyCode.DOWN){list.requestFocus();list.getSelectionModel().selectFirst();e.consume();}
        });
        search.setOnAction(e->{if(shown.size()==1)choose(shown.getFirst());});
        search.textProperty().addListener((o,old,value)->filter());
        downloaded.setOnAction(e->filter());
        VBox.setVgrow(list,Priority.ALWAYS);
        status.getStyleClass().add("muted");status.setWrapText(true);status.setMaxWidth(Double.MAX_VALUE);HBox.setHgrow(status,Priority.ALWAYS);
        var update=new Button(i18n.text("refresh"));update.setId("refresh-catalogue");update.setMinWidth(USE_PREF_SIZE);update.setOnAction(e->refresh.run());
        var footer=new HBox(12,status,update);footer.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(filters,list,footer);
    }
    public void update(List<Recitation> catalogue,Collection<Download> downloads,Recitation current) {
        var next=new HashMap<String,Integer>();
        downloads.stream().filter(Download::ready).forEach(d->next.merge(d.code(),1,Integer::sum));
        counts=next;selected=current;
        if(!all.equals(catalogue))all.setAll(catalogue);
        downloaded.setDisable(next.isEmpty());if(next.isEmpty())downloaded.setSelected(false);
        filter();list.refresh();
    }
    public void status(String text){status.setText(text);}
    /** Starts each visit from the current reciter rather than an old search. */
    public void open(){search.clear();filter();list.scrollTo(selected);search.requestFocus();}
    public void focusSearch(){search.requestFocus();search.selectAll();}
    private void filter() {
        String query=I18n.normalize(search.getText());boolean local=downloaded.isSelected();
        shown.setPredicate(r->(!local||counts.containsKey(r.code()))
                &&I18n.normalize(r.nameAr()+" "+r.nameEn()+" "+r.style()+" "+i18n.text(r.style())).contains(query));
        list.getSelectionModel().select(selected);
    }
    private void choose(Recitation value){if(value!=null)chosen.accept(value,downloaded.isSelected());}
}
