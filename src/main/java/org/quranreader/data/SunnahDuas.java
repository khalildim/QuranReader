package org.quranreader.data;

import com.google.gson.Gson;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Offline hadith excerpts with independently checked references and attributed gradings. */
public final class SunnahDuas {
    public record Source(int number,String text,String referenceAr,String referenceEn,
            String gradeAr,String gradeEn,boolean disputed,List<String> sourceUrls,String noteAr,String noteEn,String occasionAr,String occasionEn) {
        public String id(){return "hadith-islamonline-"+number;}
        public DuaLibrary.Entry entry(){return new DuaLibrary.Entry(id(),text,referenceAr,0,0);}
        public String reference(boolean arabic){return arabic?referenceAr:referenceEn;}
        public String grade(boolean arabic){return arabic?gradeAr:gradeEn;}
        /** The prayer or moment for which it was transmitted, or empty. */
        public String occasion(boolean arabic){String value=arabic?occasionAr:occasionEn;return value==null?"":value;}
        public String note(boolean arabic){return arabic?noteAr:noteEn;}
    }
    private record Catalog(int schema,String reviewedOn,String selectionUrl,List<Source> entries) {}
    private final Catalog catalog;
    private final Map<String,Source> byId;
    public SunnahDuas() {
        try(var stream=SunnahDuas.class.getResourceAsStream("/data/duas-sunnah.json")) {
            if(stream==null)throw new IOException("Missing dua catalog");
            var loaded=new Gson().fromJson(new InputStreamReader(stream,StandardCharsets.UTF_8),Catalog.class);
            if(loaded==null||loaded.schema()!=1||loaded.entries()==null||loaded.entries().size()!=50
                    ||loaded.reviewedOn()==null||loaded.selectionUrl()==null)throw new IOException("Invalid dua catalog");
            var entries=new ArrayList<Source>();var index=new HashMap<String,Source>();
            for(var source:loaded.entries()) {
                if(source==null||source.number()!=entries.size()+1||blank(source.text())
                        ||source.text().length()>DuaLibrary.MAX_TEXT||blank(source.referenceAr())
                        ||source.referenceAr().length()>DuaLibrary.MAX_REFERENCE||blank(source.referenceEn())
                        ||blank(source.gradeAr())||blank(source.gradeEn())||source.noteAr()==null||source.noteEn()==null
                        ||source.sourceUrls()==null||source.sourceUrls().isEmpty()
                        ||source.sourceUrls().stream().anyMatch(url->url==null||!url.startsWith("https://"))
                        ||source.disputed()!=(source.number()==49))throw new IOException("Invalid dua source");
                var safe=new Source(source.number(),source.text(),source.referenceAr(),source.referenceEn(),
                        source.gradeAr(),source.gradeEn(),source.disputed(),List.copyOf(source.sourceUrls()),source.noteAr(),source.noteEn(),source.occasionAr(),source.occasionEn());
                entries.add(safe);index.put(safe.id(),safe);
            }
            catalog=new Catalog(loaded.schema(),loaded.reviewedOn(),loaded.selectionUrl(),List.copyOf(entries));byId=Map.copyOf(index);
        } catch(IOException|RuntimeException e){throw new IllegalStateException("Bundled dua sources could not be read",e);}
    }
    private static boolean blank(String text){return text==null||text.isBlank();}
    public List<Source> sources(){return catalog.entries();}
    public String selectionUrl(){return catalog.selectionUrl();}
    public String reviewedOn(){return catalog.reviewedOn();}
    public Optional<Source> source(DuaLibrary.Entry entry) {
        var source=byId.get(entry.id());
        // An edited entry must never retain an authenticated quotation label.
        return source!=null&&source.entry().equals(entry)?Optional.of(source):Optional.empty();
    }
}
