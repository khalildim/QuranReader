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
    /** Search text without vowel marks, letter variants or case. */
    public static String normalize(String value) {
        return java.text.Normalizer.normalize(value,java.text.Normalizer.Form.NFKD).replaceAll("\\p{M}","").replace("ـ","")
                .replace('أ','ا').replace('إ','ا').replace('آ','ا').toLowerCase(Locale.ROOT).trim();
    }
    public String text(String key,Object... values) {
        String pattern=bundle.containsKey(key)?bundle.getString(key):key;
        return values.length==0?pattern:new MessageFormat(pattern,locale).format(values);
    }
}
