package org.quranreader;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

class SearchableList<T> {
    private final TextField search = new TextField();
    private final ListView<T> list;
    private final VBox view;
    private final List<T> all;
    private boolean filtering;

    SearchableList(String title, String prompt, List<T> items, Function<T, String> searchableText) {
        all = List.copyOf(items);
        var filtered = new FilteredList<>(FXCollections.observableArrayList(items), item -> true);
        list = new ListView<>(filtered);
        list.setAccessibleText(title);
        list.setPlaceholder(new Label("No matches"));
        list.setFixedCellSize(42);
        search.setPromptText(prompt);
        search.setAccessibleText(prompt);
        search.textProperty().addListener((obs, previous, value) -> {
            String query = normalize(value);
            T selected = list.getSelectionModel().getSelectedItem();
            filtering = true;
            try {
                // FilteredList can temporarily transfer a selected index to another item.
                // Searching must never change playback or implicitly select a new reciter.
                list.getSelectionModel().clearSelection();
                filtered.setPredicate(item -> normalize(searchableText.apply(item)).contains(query));
                if (selected != null && filtered.contains(selected)) list.getSelectionModel().select(selected);
            } finally { filtering = false; }
        });
        Label heading = new Label(title);
        heading.getStyleClass().add("section-heading");
        view = new VBox(8, heading, search, list);
        VBox.setVgrow(list, Priority.ALWAYS);
        view.setMinHeight(150);
    }

    private static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).trim();
    }

    public VBox getView() { return view; }
    public ListView<T> getListView() { return list; }
    public List<T> getItems() { return all; }
    public boolean isFiltering() { return filtering; }
    public void select(T item) {
        if (!list.getItems().contains(item)) search.clear();
        list.getSelectionModel().select(item);
        list.scrollTo(item);
    }
}
