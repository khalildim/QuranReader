package org.quranreader.data;

import static org.junit.jupiter.api.Assertions.*;
import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;
import java.util.zip.*;
import org.junit.jupiter.api.Test;

class TafsirTextTest {
    private byte[] resource() throws IOException {
        try(var stream=getClass().getResourceAsStream("/data/tafsir-muyassar.zip")){return Objects.requireNonNull(stream).readAllBytes();}
    }
    private Map<String,byte[]> files() throws IOException {
        var result=new LinkedHashMap<String,byte[]>();
        try(var zip=new ZipInputStream(new ByteArrayInputStream(resource()))) {
            for(var entry=zip.getNextEntry();entry!=null;entry=zip.getNextEntry())result.put(entry.getName(),zip.readAllBytes());
        }
        return result;
    }
    private static byte[] archive(Map<String,byte[]> files) throws IOException {
        var result=new ByteArrayOutputStream();
        try(var zip=new ZipOutputStream(result)) {
            for(var file:files.entrySet()){zip.putNextEntry(new ZipEntry(file.getKey()));zip.write(file.getValue());zip.closeEntry();}
        }
        return result.toByteArray();
    }
    @Test void all6236ReferencesPreserveExactProviderStringsAndNotes() throws Exception {
        var quran=new QuranText();var tafsir=new TafsirText(quran);var files=files();int count=0;
        for(var surah:quran.surahs()) {
            var source=JsonParser.parseString(new String(files.get("%03d.json".formatted(surah.number())),StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("result");
            for(var verse:surah.verses()) {
                var entry=tafsir.entry(verse.surah(),verse.ayah());var row=source.get(verse.ayah()-1).getAsJsonObject();
                assertEquals(verse.surah(),entry.surah());assertEquals(verse.ayah(),entry.ayah());
                assertEquals(row.get("translation").getAsString(),entry.text());
                assertEquals(row.get("footnotes").getAsString(),entry.footnotes());count++;
            }
        }
        assertEquals(6236,count);
        assertEquals("4c75c832cab3783c47e27ba346d28c48dce1dd31da3e7862df1cc18908039f6a",
                TafsirText.hash(tafsir.entry(2,282).text().getBytes(StandardCharsets.UTF_8)));
        assertThrows(IllegalArgumentException.class,()->tafsir.entry(0,1));
        assertThrows(IllegalArgumentException.class,()->tafsir.entry(114,7));
    }
    @Test void anyArchiveByteChangeFailsBeforeTextIsRead() throws Exception {
        byte[] bytes=resource();bytes[bytes.length/2]^=1;
        assertThrows(IOException.class,()->new TafsirText(bytes,new QuranText(),TafsirText.SHA256));
    }
    @Test void arabicWindowsNumberFormattingDoesNotChangeArchivePaths() throws Exception {
        Locale previous=Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-SA"));
            var tafsir=new TafsirText(new QuranText());
            assertEquals(282,tafsir.entry(2,282).ayah());
            assertEquals(6,tafsir.entry(114,6).ayah());
        } finally {Locale.setDefault(previous);}
    }
    @Test void missingSourceNoticesAreRejectedEvenWithMatchingArchiveDigest() throws Exception {
        var files=files();files.remove("terms.html");var bytes=archive(files);
        assertThrows(IOException.class,()->new TafsirText(bytes,new QuranText(),TafsirText.hash(bytes)));
    }
    @Test void differentEditionAndAlteredSurahFailValidation() throws Exception {
        var files=files();var metadata=JsonParser.parseString(new String(files.get("metadata.json"),StandardCharsets.UTF_8)).getAsJsonObject();
        metadata.addProperty("version","9.9.9");files.put("metadata.json",metadata.toString().getBytes(StandardCharsets.UTF_8));
        byte[] different=archive(files);
        assertThrows(IOException.class,()->new TafsirText(different,new QuranText(),TafsirText.hash(different)));
        files=files();files.put("001.json","{}".getBytes(StandardCharsets.UTF_8));byte[] altered=archive(files);
        assertThrows(IOException.class,()->new TafsirText(altered,new QuranText(),TafsirText.hash(altered)));
    }
    @Test void missingDuplicateMisnumberedOrEmptyAyahsCannotPassWithUpdatedChecksums() throws Exception {
        List<Consumer<JsonArray>> corruptions=List.of(
                rows->rows.remove(0),
                rows->rows.set(1,rows.get(0).deepCopy()),
                rows->rows.get(0).getAsJsonObject().addProperty("sura","2"),
                rows->rows.get(0).getAsJsonObject().addProperty("translation",""),
                rows->rows.get(0).getAsJsonObject().addProperty("translation","<b>Unexpected markup</b>"),
                rows->rows.get(0).getAsJsonObject().remove("footnotes"));
        for(var corrupt:corruptions) {
            var files=files();var surah=JsonParser.parseString(new String(files.get("001.json"),StandardCharsets.UTF_8)).getAsJsonObject();
            corrupt.accept(surah.getAsJsonArray("result"));byte[] replacement=surah.toString().getBytes(StandardCharsets.UTF_8);files.put("001.json",replacement);
            var metadata=JsonParser.parseString(new String(files.get("metadata.json"),StandardCharsets.UTF_8)).getAsJsonObject();
            metadata.getAsJsonObject("sha256").addProperty("1",TafsirText.hash(replacement));files.put("metadata.json",metadata.toString().getBytes(StandardCharsets.UTF_8));
            byte[] bytes=archive(files);
            assertThrows(IOException.class,()->new TafsirText(bytes,new QuranText(),TafsirText.hash(bytes)));
        }
    }
}
