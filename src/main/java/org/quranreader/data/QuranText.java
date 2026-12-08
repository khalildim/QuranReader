package org.quranreader.data;

import com.google.gson.JsonParser;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

public final class QuranText {
    public record Verse(int surah, int ayah, String text) { }
    public record Surah(int number, String english, String arabic, List<Verse> verses) {
        public String name(boolean ar) { return ar ? arabic : english; }
    }
    private final List<Surah> surahs;
    public QuranText() throws IOException {
        byte[] source;
        try (var stream = QuranText.class.getResourceAsStream("/data/quran-uthmani.txt")) {
            if (stream == null) throw new IOException("Bundled Quran text is missing.");
            source = stream.readAllBytes();
        }
        try {
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source));
            if (!hash.equals("bf4f57b968d03f4131c070b1e285da9be0e0a108a21c910e872801ca273312c8"))
                throw new IOException("Quran text integrity check failed.");
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
        Map<Integer, List<Verse>> verses = new TreeMap<>();
        for (String line : new String(source, StandardCharsets.UTF_8).split("\\R")) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] parts = line.split("\\|", 3);
            if (parts.length != 3) throw new IOException("Invalid Quran text row.");
            int surah = Integer.parseInt(parts[0]), ayah = Integer.parseInt(parts[1]);
            var list = verses.computeIfAbsent(surah, key -> new ArrayList<>());
            if (ayah != list.size() + 1 || parts[2].isBlank()) throw new IOException("Non-sequential Quran text.");
            list.add(new Verse(surah, ayah, parts[2]));
        }
        if (verses.size() != 114 || verses.values().stream().mapToInt(List::size).sum() != 6236)
            throw new IOException("Incomplete Quran text.");
        var result = new ArrayList<Surah>();
        try (var stream = QuranText.class.getResourceAsStream("/surah.json")) {
            if (stream == null) throw new IOException("Surah metadata is missing.");
            var json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var item : json.getAsJsonArray("surah")) {
                var obj = item.getAsJsonObject();
                int number = obj.get("number").getAsInt();
                result.add(new Surah(number, obj.get("name").getAsString(),
                        obj.get("name_ar").getAsString(), List.copyOf(verses.get(number))));
            }
        }
        result.sort(Comparator.comparingInt(Surah::number));
        surahs = List.copyOf(result);
    }
    public List<Surah> surahs() { return surahs; }
    public Surah surah(int number) {
        if (number < 1 || number > 114) throw new IllegalArgumentException("Invalid surah number");
        return surahs.get(number - 1);
    }
}
