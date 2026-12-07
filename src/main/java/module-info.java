module org.quranreader {
    requires javafx.controls;
    requires javafx.fxml;
    requires json.simple;
    requires javafx.media;



    opens org.quranreader to javafx.fxml;
    exports org.quranreader;
}