package org.quranreader.data;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.zip.ZipInputStream;

/** Pinned QuranEnc edition. Text and footnotes are never rewritten or normalized. */
public final class TafsirText {
    public static final String VERSION="1.0.1";
    public static final String SOURCE="https://quranenc.com/en/browse/arabic_moyassar";
    public static final String TERMS="https://quranenc.com/en/home/about/";
    public static final String SHA256="11fa38f301febeb6fcaa98f22c3775d7abd8b10fef38b9aace611a16d2303ea8";
    public record Entry(int surah,int ayah,String text,String footnotes) {}
    private final List<List<Entry>> surahs;

    public TafsirText(QuranText quran) throws IOException {
        this(resource(),quran,SHA256);
    }
    private static byte[] resource() throws IOException {
        try(var stream=TafsirText.class.getResourceAsStream("/data/tafsir-muyassar.zip")) {
            if(stream==null)throw new IOException("Bundled tafsir is missing.");
            return stream.readAllBytes();
        }
    }
    // Package-private for corruption/coverage tests. Production always uses the pinned digest above.
    TafsirText(byte[] archive,QuranText quran,String expectedHash) throws IOException {
        if(!hash(archive).equals(expectedHash))throw new IOException("Tafsir integrity check failed.");
        var files=new HashMap<String,byte[]>();
        try(var zip=new ZipInputStream(new ByteArrayInputStream(archive),StandardCharsets.UTF_8)) {
            int total=0;
            for(var entry=zip.getNextEntry();entry!=null;entry=zip.getNextEntry()) {
                byte[] bytes=zip.readNBytes(12_000_001);total+=bytes.length;
                if(entry.isDirectory()||bytes.length>12_000_000||total>30_000_000||files.size()>=117
                        ||files.putIfAbsent(entry.getName(),bytes)!=null)
                    throw new IOException("Invalid tafsir archive.");
            }
        }
        try {
            if(files.size()!=117||!files.containsKey("source-card.html")||!files.containsKey("terms.html"))
                throw new IOException("Missing tafsir source notices.");
            var metadata=json(files.get("metadata.json")).getAsJsonObject();
            if(!"arabic_moyassar".equals(metadata.get("key").getAsString())
                    ||!VERSION.equals(metadata.get("version").getAsString())
                    ||!SOURCE.equals(metadata.get("source").getAsString())
                    ||metadata.get("verses").getAsInt()!=6236)
                throw new IOException("Unexpected tafsir edition.");
            var result=new ArrayList<List<Entry>>();int id=0;
            for(int surah=1;surah<=114;surah++) {
                byte[] bytes=files.get(String.format(Locale.ROOT,"%03d.json",surah));
                if(bytes==null||!hash(bytes).equals(metadata.getAsJsonObject("sha256").get(""+surah).getAsString()))
                    throw new IOException("Tafsir surah checksum failed.");
                var rows=json(bytes).getAsJsonObject().getAsJsonArray("result");
                if(rows.size()!=quran.surah(surah).verses().size())throw new IOException("Incomplete tafsir surah.");
                var entries=new ArrayList<Entry>();
                for(int ayah=1;ayah<=rows.size();ayah++) {
                    var row=rows.get(ayah-1).getAsJsonObject();
                    if(row.get("sura").getAsInt()!=surah||row.get("aya").getAsInt()!=ayah||row.get("id").getAsInt()!=++id)
                        throw new IOException("Incorrect tafsir reference.");
                    String text=string(row,"translation"),footnotes=string(row,"footnotes");
                    if(text.isBlank()||text.matches("(?s).*<[^>]+>.*")||footnotes.matches("(?s).*<[^>]+>.*"))
                        throw new IOException("Unexpected tafsir content format.");
                    entries.add(new Entry(surah,ayah,text,footnotes));
                }
                result.add(List.copyOf(entries));
            }
            if(id!=6236)throw new IOException("Incomplete tafsir edition.");
            surahs=List.copyOf(result);
        } catch(RuntimeException e) {throw new IOException("Invalid tafsir data.",e);}
    }
    private static String string(JsonObject row,String name) throws IOException {
        var value=row.get(name);
        if(value==null||!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isString())
            throw new IOException("Missing tafsir text.");
        return value.getAsString();
    }
    private static JsonElement json(byte[] bytes) {
        return JsonParser.parseString(new String(Objects.requireNonNull(bytes),StandardCharsets.UTF_8));
    }
    static String hash(byte[] bytes) {
        try {return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}
        catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    public Entry entry(int surah,int ayah) {
        if(surah<1||surah>114||ayah<1||ayah>surahs.get(surah-1).size())
            throw new IllegalArgumentException("Invalid tafsir reference");
        return surahs.get(surah-1).get(ayah-1);
    }
    public static String sourceUrl(int surah,int ayah) {return SOURCE+"/"+surah+"#"+ayah;}
}
