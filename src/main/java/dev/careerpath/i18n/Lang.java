package dev.careerpath.i18n;

import java.util.Locale;

/** Supported interface/content languages. */
public enum Lang {
    RU("ru", "ltr"), EN("en", "ltr"), HE("he", "rtl");

    public static final Lang DEFAULT = EN;

    private final String code;
    private final String dir;

    Lang(String code, String dir) { this.code = code; this.dir = dir; }

    public String code() { return code; }
    public String dir() { return dir; }
    public Locale locale() { return Locale.forLanguageTag(code); }

    /** Lenient parser: accepts "ru", "he-IL", "iw" (legacy Hebrew code), any case. Falls back to {@code def}. */
    public static Lang parse(String s, Lang def) {
        if (s == null) return def;
        String t = s.trim().toLowerCase(Locale.ROOT);
        if (t.length() < 2) return def;
        return switch (t.substring(0, 2)) {
            case "ru" -> RU;
            case "en" -> EN;
            case "he", "iw" -> HE;
            default -> def;
        };
    }
}
