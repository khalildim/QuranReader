package org.quranreader;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;
import org.json.simple.parser.ParseException;

/** Reads bundled data from the classpath, including when running from a JAR. */
public final class JsonParser {
    private JsonParser() { }

    public static JSONObject readResource(String resource) throws IOException {
        var stream = JsonParser.class.getResourceAsStream(resource);
        if (stream == null) throw new IOException("Missing application resource: " + resource);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            Object value = new JSONParser().parse(reader);
            if (value instanceof JSONObject object) return object;
            throw new IOException("Expected a JSON object in " + resource);
        } catch (ParseException e) {
            throw new IOException("Invalid JSON in " + resource, e);
        }
    }
}
