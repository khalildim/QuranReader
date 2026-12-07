package org.quranreader;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import models.Reciter;
import models.Surah;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;

public final class QuranLibrary {
    private QuranLibrary() { }

    public static List<Reciter> loadReciters() throws IOException {
        var result = new ArrayList<Reciter>();
        var ids = new HashSet<String>();
        for (Object value : array("/reciters.json", "reciters")) {
            JSONObject item = object(value);
            String id = string(item, "id");
            if (!ids.add(id)) throw new IOException("Duplicate reciter: " + id);
            result.add(new Reciter(id, string(item, "name"), string(item, "basePath"),
                    string(item, "filePattern")));
        }
        if (result.isEmpty()) throw new IOException("No reciters are configured.");
        return List.copyOf(result);
    }

    public static List<Surah> loadSurahs() throws IOException {
        var result = new ArrayList<Surah>();
        var numbers = new HashSet<Integer>();
        for (Object value : array("/surah.json", "surah")) {
            JSONObject item = object(value);
            if (!(item.get("number") instanceof Long number) || number < 1 || number > 114
                    || !numbers.add(number.intValue())) {
                throw new IOException("Invalid or duplicate surah number.");
            }
            result.add(new Surah(number.intValue(), string(item, "name"), string(item, "name_ar")));
        }
        if (result.size() != 114) throw new IOException("Expected all 114 surahs.");
        result.sort(java.util.Comparator.comparingInt(Surah::getNumber));
        return List.copyOf(result);
    }

    private static JSONArray array(String resource, String key) throws IOException {
        if (JsonParser.readResource(resource).get(key) instanceof JSONArray items) return items;
        throw new IOException("Missing list '" + key + "' in " + resource);
    }

    private static JSONObject object(Object value) throws IOException {
        if (value instanceof JSONObject item) return item;
        throw new IOException("Invalid entry in the application data.");
    }

    private static String string(JSONObject item, String key) throws IOException {
        if (item.get(key) instanceof String value && !value.isBlank()) return value.trim();
        throw new IOException("Missing or empty field: " + key);
    }
}
