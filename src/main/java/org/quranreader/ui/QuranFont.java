package org.quranreader.ui;

import java.io.IOException;
import javafx.scene.text.Font;

/** Bundled Unicode fonts; the choice changes presentation, never Quran characters. */
public enum QuranFont {
    HAFS("hafs", "KFGQPC HAFS Uthmanic Script", "UthmanicHafs_V22.ttf"),
    SCHEHERAZADE("scheherazade", "Scheherazade New", "ScheherazadeNew-Regular.ttf");

    /**
     * The fonts a reader can choose. Hafs is not among them: it is made for the QPC text, and with the Tanzil text of
     * this app it draws U+06DF (3,988 places) as a large disc inside the word and doubles every ayah number.
     */
    public static final java.util.List<QuranFont> CHOICES=java.util.List.of(SCHEHERAZADE);
    public static final QuranFont DEFAULT=CHOICES.getFirst();

    private final String id,family,file;
    private boolean loaded;
    QuranFont(String id,String family,String file){this.id=id;this.family=family;this.file=file;}
    public String id(){return id;}
    public String family(){return family;}
    public String resource(){return "/fonts/"+file;}
    public String css(){return "-fx-font-family: '"+family+"'; -fx-font-weight: normal;";}
    public synchronized Font font(double size) {
        if(!loaded) {
            try(var in=QuranFont.class.getResourceAsStream(resource())) {
                Font result=in==null?null:Font.loadFont(in,size);
                if(result==null||!family.equals(result.getFamily()))throw new IOException("Invalid Quran font: "+file);
                loaded=true;
            }catch(IOException e){throw new IllegalStateException("Could not load bundled Quran font",e);}
        }
        return Font.font(family,size);
    }
    public static QuranFont fromId(String id) {
        for(var value:CHOICES)if(value.id.equals(id))return value;
        return DEFAULT;
    }
}
