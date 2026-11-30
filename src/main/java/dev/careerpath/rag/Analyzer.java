package dev.careerpath.rag;

import dev.careerpath.i18n.Lang;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Language-aware text analysis for retrieval: lower-casing, alias folding (AI, ML, income, cyber…),
 * stop-word removal and light stemmers for Russian, English and Hebrew.
 * One immutable instance per language; use {@link #of(Lang)}.
 */
public final class Analyzer {
    private static final int FLAGS = Pattern.UNICODE_CHARACTER_CLASS | Pattern.CASE_INSENSITIVE;
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern NIQQUD = Pattern.compile("[\\u0591-\\u05BD\\u05BF-\\u05C7]");
    private static final Pattern HE_INNER_QUOTES = Pattern.compile("(?<=\\p{L})[\\u05F3\\u05F4'\\u2019\"`](?=\\p{L})");

    private static final Map<Lang, Analyzer> CACHE = new EnumMap<>(Lang.class);

    public static Analyzer of(Lang lang) { return CACHE.get(lang); }

    private final Lang lang;
    private final List<Pattern[]> aliasPatterns = new ArrayList<>(); // pairs: [pattern]
    private final List<String> aliasReplacements = new ArrayList<>();
    private final Set<String> stop;
    private final Set<String> stopStems = new HashSet<>(); // Hebrew only: catches stop words carrying a prefix (המקצוע)

    private Analyzer(Lang lang) {
        this.lang = lang;
        switch (lang) {
            case RU -> {
                alias("искусственн\\p{L}*\\s+интеллект\\p{L}*", " ai ");
                alias("(?<![\\p{L}\\d])ии(?![\\p{L}\\d])", " ai ");
                alias("нейросет\\p{L}*|нейронн\\p{L}*\\s+сет\\p{L}*", " ai ");
                alias("машинн\\p{L}*\\s+обучени\\p{L}*", " ml ");
                alias("зарплат\\p{L}*|зарабат\\p{L}*|заработ\\p{L}*|оплат\\p{L}*\\s+труда|платят|получает", " доход ");
                alias("кибер(?=\\p{L})", "кибер ");
                stop = words(RU_STOP, EN_BASIC_STOP);
            }
            case EN -> {
                alias("artificial\\s+intelligence|neural\\s+net(?:work)?s?", " ai ");
                alias("machine\\s+learning", " ml ");
                alias("salar(?:y|ies)|wages?|earn(?:s|ed|ing|ings)?|incomes?|(?<![\\p{L}\\d])pay(?:s|ing)?(?![\\p{L}\\d])|(?<![\\p{L}\\d])paid(?![\\p{L}\\d])", " income ");
                alias("cyber(?=\\p{L})", "cyber ");
                stop = words(EN_STOP);
            }
            default -> { // HE
                alias("בינה\\s+מלאכותית|רשתות\\s+נוירונים|רשת\\s+נוירונים", " ai ");
                alias("למידת\\s+מכונה|למידה\\s+חישובית", " ml ");
                alias("מזג\\s+האוויר", " מזגאויר ");
                alias("נעלמ\\p{L}*|נעלם|להיעלם|היעלמות|ייעלמו|דועכ\\p{L}*|דעיכה|בדעיכה", " דעיכה ");
                alias("שכר|משכורת|משכורות|מרוויח\\p{L}*|הכנסות|הכנסה", " הכנסה ");
                stop = words(HE_STOP, EN_BASIC_STOP);
                for (String w : stop) stopStems.add(stem(w));
            }
        }
    }

    private void alias(String regex, String replacement) {
        aliasPatterns.add(new Pattern[] {Pattern.compile(regex, FLAGS)});
        aliasReplacements.add(replacement);
    }

    private Set<String> words(String[]... lists) {
        Set<String> out = new HashSet<>();
        for (String[] l : lists) for (String w : l) out.add(fold(w.toLowerCase().replace('ё', 'е')));
        return out;
    }

    public Lang lang() { return lang; }

    // ------------------------------------------------------------------ public API

    public String normalize(String s) {
        if (s == null) return "";
        String t = s.toLowerCase();
        if (lang == Lang.HE) {
            t = t.replace('\u05BE', ' ');
            t = NIQQUD.matcher(t).replaceAll("");
            t = HE_INNER_QUOTES.matcher(t).replaceAll("");
        } else {
            t = t.replace('ё', 'е');
        }
        for (int i = 0; i < aliasPatterns.size(); i++) {
            t = aliasPatterns.get(i)[0].matcher(t).replaceAll(aliasReplacements.get(i));
        }
        return fold(t);
    }

    /** Stemmed, stop-word-free tokens (duplicates and order preserved). */
    public List<String> tokens(String s) {
        List<String> out = new ArrayList<>();
        var m = WORD.matcher(normalize(s));
        while (m.find()) {
            String w = m.group();
            String st = stem(w);
            if (stop.contains(w) || stopStems.contains(st)) continue;
            if (st.length() >= 2 || w.chars().anyMatch(Character::isDigit)) out.add(st);
        }
        return out;
    }

    public List<String> sentences(String s) {
        List<String> out = new ArrayList<>();
        for (String part : s.split("(?<=[.!?])\\s+")) {
            String t = part.trim();
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    // ------------------------------------------------------------------ stemming

    /** Folds Hebrew final letters into their regular forms so inflections compare equal. */
    private String fold(String t) {
        if (lang != Lang.HE) return t;
        StringBuilder sb = null;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            char r = switch (c) {
                case '\u05DA' -> '\u05DB'; // ך → כ
                case '\u05DD' -> '\u05DE'; // ם → מ
                case '\u05DF' -> '\u05E0'; // ן → נ
                case '\u05E3' -> '\u05E4'; // ף → פ
                case '\u05E5' -> '\u05E6'; // ץ → צ
                default -> c;
            };
            if (r != c && sb == null) { sb = new StringBuilder(t); }
            if (sb != null) sb.setCharAt(i, r);
        }
        return sb == null ? t : sb.toString();
    }

    private static boolean isHebrew(String w) {
        return w.chars().anyMatch(c -> c >= 0x05D0 && c <= 0x05EA);
    }

    private static boolean isCyrillic(String w) {
        return w.chars().anyMatch(c -> c >= 'а' && c <= 'я');
    }

    String stem(String w) {
        if (isHebrew(w)) return stemHebrew(w);
        if (isCyrillic(w)) return stemRussian(w);
        return stemEnglish(w);
    }

    private static final String HE_PREFIXES = "ובכלמהש";
    private static final String[] HE_SUFFIXES = {"ימ", "ות", "ית", "ה", "ת", "י"}; // already folded (ים → ימ)

    static String stemHebrew(String w) {
        String s = w;
        for (int round = 0; round < 3; round++) {
            if (s.length() >= 4 && HE_PREFIXES.indexOf(s.charAt(0)) >= 0) s = s.substring(1);
            else break;
        }
        for (String suf : HE_SUFFIXES) {
            if (s.endsWith(suf) && s.length() - suf.length() >= 3) { s = s.substring(0, s.length() - suf.length()); break; }
        }
        return s;
    }

    private static String stemEnglish(String w) {
        if (w.length() > 5 && w.endsWith("ing")) return w.substring(0, w.length() - 3);
        if (w.length() > 4 && w.endsWith("ed")) return w.substring(0, w.length() - 2);
        if (w.length() > 4 && w.endsWith("es")) return w.substring(0, w.length() - 2);
        if (w.length() > 3 && w.endsWith("s")) return w.substring(0, w.length() - 1);
        return w;
    }

    private static final String[] RU_SUFFIXES = sortedByLengthDesc(new String[] {
        "иями", "ями", "ами", "ого", "его", "ому", "ему", "ыми", "ими", "ться", "ешь", "ишь", "ете", "ите",
        "ых", "их", "ой", "ый", "ий", "ая", "яя", "ое", "ее", "ые", "ие", "ую", "юю", "ом", "ем", "ах", "ях",
        "ов", "ев", "ей", "ам", "ям", "ть", "ет", "ют", "ут", "ит", "ат", "ят", "ла", "ли", "ло", "ал", "ил",
        "ия", "ие", "ию", "ии",
        "а", "я", "ы", "и", "е", "у", "ю", "о", "ь", "й"
    });

    private static String[] sortedByLengthDesc(String[] in) {
        String[] copy = in.clone();
        Arrays.sort(copy, (a, b) -> Integer.compare(b.length(), a.length()));
        return copy;
    }

    private static String stemRussian(String w) {
        if (w.length() <= 3) return w;
        String best = w;
        for (String suf : RU_SUFFIXES) {
            if (w.endsWith(suf) && w.length() - suf.length() >= 3) { best = w.substring(0, w.length() - suf.length()); break; }
        }
        return best.length() > 7 ? best.substring(0, 7) : best;
    }

    // ------------------------------------------------------------------ stop-words

    private static final String[] EN_BASIC_STOP = {"the", "a", "an", "is", "are", "of", "to", "in", "and", "for", "what", "how", "about", "me", "tell", "do", "does"};

    private static final String[] EN_STOP = {
        "the", "a", "an", "is", "are", "was", "were", "be", "been", "am", "of", "to", "in", "on", "at", "by", "for", "with", "from", "as",
        "and", "or", "not", "no", "if", "so", "but", "than", "then", "that", "this", "these", "those", "there", "it", "its",
        "i", "me", "my", "you", "your", "we", "our", "they", "their", "he", "she", "his", "her",
        "what", "which", "who", "whom", "whose", "when", "where", "why", "how", "about", "tell", "show", "give", "explain", "describe", "compare",
        "do", "does", "did", "can", "could", "should", "would", "will", "shall", "may", "might", "must", "have", "has", "had",
        "need", "needs", "needed", "want", "like", "really", "very", "much", "many", "more", "most", "some", "any", "all",
        "s", "t", "re", "m", "ll", "ve", "d", "today", "now", "please", "get", "got", "become", "become",
        "job", "jobs", "career", "careers", "profession", "professions", "occupation", "occupations"};

    private static final String[] HE_STOP = {
        "את", "של", "על", "עם", "מה", "איך", "אני", "אתה", "את", "הוא", "היא", "הם", "הן", "אנחנו", "זה", "זאת", "זו", "לא", "כן", "גם",
        "או", "אם", "אבל", "כי", "יש", "אין", "צריך", "צריכה", "צריכים", "איזה", "איזו", "אילו", "אלו", "מי", "למה", "מתי", "איפה", "כמה",
        "ספר", "תספר", "תספרי", "תגיד", "תגידי", "הסבר", "תסביר", "תסבירי", "הראה", "השווה", "לי", "אותי", "כדי", "היה", "היתה", "להיות",
        "כל", "יותר", "מאוד", "עד", "אל", "מן", "בין", "לפני", "אחרי", "כמו", "רק", "עוד", "כבר", "אז", "פה", "שם", "היום", "עכשיו", "אפשר",
        "רוצה", "רוצים", "הולכים", "הולכות", "מקצוע", "מקצועות", "עבודה", "עבודות", "קריירה", "תפקיד", "ש", "ה", "ו", "ב", "ל", "מ", "כ", "בבקשה", "הכי", "אשר"};

    private static final String[] RU_STOP = {
        "и", "в", "во", "не", "что", "он", "на", "я", "с", "со", "как", "а", "то", "все", "она", "так", "его", "но",
        "да", "ты", "к", "у", "же", "вы", "за", "бы", "по", "только", "ее", "мне", "было", "вот", "от", "меня",
        "еще", "нет", "о", "из", "ему", "теперь", "когда", "даже", "ну", "вдруг", "ли", "если", "уже", "или", "ни",
        "быть", "был", "него", "до", "вас", "нибудь", "опять", "уж", "вам", "ведь", "там", "потом", "себя", "ничего",
        "ей", "может", "они", "тут", "где", "есть", "надо", "ней", "для", "мы", "тебя", "их", "чем", "была", "сам",
        "чтоб", "без", "будто", "чего", "раз", "тоже", "себе", "под", "будет", "ж", "тогда", "кто", "этот", "того",
        "потому", "этого", "какой", "какая", "какие", "какое", "совсем", "ним", "здесь", "этом", "один", "почти",
        "мой", "тем", "чтобы", "нее", "сейчас", "были", "куда", "зачем", "всех", "никогда", "можно", "при", "наконец",
        "два", "об", "другой", "хоть", "после", "над", "больше", "тот", "через", "эти", "нас", "про", "всего", "них",
        "три", "эту", "моя", "впрочем", "свою", "этой", "перед", "иногда", "лучше", "чуть", "том", "нельзя", "такой",
        "им", "более", "всегда", "конечно", "всю", "между", "это", "очень", "нужно", "стоит", "хочу", "хотел", "хотела",
        "сколько", "почему", "такое", "такая", "такие", "нужны", "нужен", "нужна", "расскажи", "расскажите", "скажи",
        "подскажи", "объясни", "покажи", "дай", "сравни", "какую", "какого",
        "профессия", "профессии", "профессию", "профессией", "работа", "работать", "работы", "работе", "специальность"};

    // must come after the stop-word arrays above: static initialisers run in textual order
    static { for (Lang l : Lang.values()) CACHE.put(l, new Analyzer(l)); }
}
