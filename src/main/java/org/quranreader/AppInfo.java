package org.quranreader;

import java.io.IOException;
import java.util.Properties;

public final class AppInfo {
    private static final Properties CONFIG = new Properties();
    static {
        try (var input = AppInfo.class.getResourceAsStream("/app.properties")) {
            if (input == null) throw new IOException("Missing application configuration");
            CONFIG.load(input);
        } catch (IOException e) { throw new ExceptionInInitializerError(e); }
    }
    private AppInfo() { }
    public static String version() { return CONFIG.getProperty("version"); }
    public static String feedbackKey() {
        return System.getProperty("quranreader.feedback.key", CONFIG.getProperty("feedback.key", ""));
    }
    public static String releaseRepository() {
        return System.getProperty("quranreader.updates.repository", CONFIG.getProperty("updates.repository", ""));
    }
}
