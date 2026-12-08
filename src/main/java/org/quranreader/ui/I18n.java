package org.quranreader.ui;
import java.text.MessageFormat;
import java.util.*;
public final class I18n {
    private final Locale locale;
    private final ResourceBundle bundle;
    public I18n(String language) {
        locale=Locale.forLanguageTag("en".equals(language)?"en":"ar");
        bundle=ResourceBundle.getBundle("i18n.messages",locale);
    }
    public boolean arabic(){return locale.getLanguage().equals("ar");}
    public Locale locale(){return locale;}
    public String text(String key,Object... values) {
        String pattern=bundle.containsKey(key)?bundle.getString(key):key;
        return values.length==0?pattern:new MessageFormat(pattern,locale).format(values);
    }
}
