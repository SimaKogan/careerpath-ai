package dev.careerpath.util;

import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal, dependency-free JSON reader/writer.
 * Parsed values: Map (LinkedHashMap), List (ArrayList), String, Double, Boolean, null.
 * Writer accepts those plus Integer/Long, Enum, Iterable, arrays and Java records.
 */
public final class Json {
    private static final int MAX_DEPTH = 64;

    private Json() {}

    public static final class JsonException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public JsonException(String message) { super(message); }
    }

    // ------------------------------------------------------------------ parse

    public static Object parse(String s) {
        if (s == null) throw new JsonException("Empty JSON");
        Parser p = new Parser(s);
        p.ws();
        Object v = p.value(0);
        p.ws();
        if (p.i != s.length()) throw new JsonException("Unexpected trailing data at position " + p.i);
        return v;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String s) {
        Object o = parse(s);
        if (o instanceof Map<?, ?> m) return (Map<String, Object>) m;
        throw new JsonException("Expected a JSON object");
    }

    // typed accessors used by services -------------------------------------

    public static String str(Map<String, Object> m, String key, String def) {
        Object v = m.get(key);
        return v instanceof String s ? s : def;
    }

    public static int integer(Map<String, Object> m, String key, int def) {
        Object v = m.get(key);
        return v instanceof Number n ? n.intValue() : def;
    }

    @SuppressWarnings("unchecked")
    public static List<Object> list(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v instanceof List<?> l ? (List<Object>) l : List.of();
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> map(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v instanceof Map<?, ?> o ? (Map<String, Object>) o : Map.of();
    }

    private static final class Parser {
        final String s;
        int i = 0;

        Parser(String s) { this.s = s; }

        void ws() {
            while (i < s.length()) {
                char c = s.charAt(i);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') i++;
                else break;
            }
        }

        Object value(int depth) {
            if (depth > MAX_DEPTH) throw new JsonException("JSON nested too deeply");
            if (i >= s.length()) throw new JsonException("Unexpected end of JSON");
            char c = s.charAt(i);
            switch (c) {
                case '{': return object(depth);
                case '[': return array(depth);
                case '"': return string();
                case 't': expect("true"); return Boolean.TRUE;
                case 'f': expect("false"); return Boolean.FALSE;
                case 'n': expect("null"); return null;
                default:
                    if (c == '-' || (c >= '0' && c <= '9')) return number();
                    throw new JsonException("Unexpected character '" + c + "' at position " + i);
            }
        }

        void expect(String lit) {
            if (!s.startsWith(lit, i)) throw new JsonException("Invalid literal at position " + i);
            i += lit.length();
        }

        Map<String, Object> object(int depth) {
            Map<String, Object> m = new LinkedHashMap<>();
            i++; // {
            ws();
            if (i < s.length() && s.charAt(i) == '}') { i++; return m; }
            while (true) {
                ws();
                if (i >= s.length() || s.charAt(i) != '"') throw new JsonException("Expected string key at position " + i);
                String k = string();
                ws();
                if (i >= s.length() || s.charAt(i) != ':') throw new JsonException("Expected ':' at position " + i);
                i++;
                ws();
                m.put(k, value(depth + 1));
                ws();
                if (i >= s.length()) throw new JsonException("Unexpected end of JSON");
                char c = s.charAt(i++);
                if (c == ',') continue;
                if (c == '}') return m;
                throw new JsonException("Expected ',' or '}' at position " + (i - 1));
            }
        }

        List<Object> array(int depth) {
            List<Object> l = new ArrayList<>();
            i++; // [
            ws();
            if (i < s.length() && s.charAt(i) == ']') { i++; return l; }
            while (true) {
                ws();
                l.add(value(depth + 1));
                ws();
                if (i >= s.length()) throw new JsonException("Unexpected end of JSON");
                char c = s.charAt(i++);
                if (c == ',') continue;
                if (c == ']') return l;
                throw new JsonException("Expected ',' or ']' at position " + (i - 1));
            }
        }

        String string() {
            StringBuilder sb = new StringBuilder();
            i++; // opening quote
            while (true) {
                if (i >= s.length()) throw new JsonException("Unterminated string");
                char c = s.charAt(i++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    if (i >= s.length()) throw new JsonException("Unterminated escape");
                    char e = s.charAt(i++);
                    switch (e) {
                        case '"': sb.append('"'); break;
                        case '\\': sb.append('\\'); break;
                        case '/': sb.append('/'); break;
                        case 'b': sb.append('\b'); break;
                        case 'f': sb.append('\f'); break;
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'u':
                            if (i + 4 > s.length()) throw new JsonException("Bad unicode escape");
                            try {
                                sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                            } catch (NumberFormatException ex) {
                                throw new JsonException("Bad unicode escape at position " + i);
                            }
                            i += 4;
                            break;
                        default: throw new JsonException("Bad escape '\\" + e + "'");
                    }
                } else if (c < 0x20) {
                    throw new JsonException("Control character in string at position " + (i - 1));
                } else {
                    sb.append(c);
                }
            }
        }

        Double number() {
            int start = i;
            if (s.charAt(i) == '-') i++;
            while (i < s.length()) {
                char c = s.charAt(i);
                if ((c >= '0' && c <= '9') || c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') i++;
                else break;
            }
            try {
                return Double.parseDouble(s.substring(start, i));
            } catch (NumberFormatException ex) {
                throw new JsonException("Invalid number at position " + start);
            }
        }
    }

    // ------------------------------------------------------------------ write

    public static String write(Object o) {
        StringBuilder sb = new StringBuilder(256);
        w(sb, o);
        return sb.toString();
    }

    private static void w(StringBuilder sb, Object o) {
        if (o == null) {
            sb.append("null");
        } else if (o instanceof String s) {
            quote(sb, s);
        } else if (o instanceof Boolean || o instanceof Integer || o instanceof Long) {
            sb.append(o);
        } else if (o instanceof Number n) {
            double d = n.doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) sb.append("null");
            else if (d == Math.rint(d) && Math.abs(d) < 1e15) sb.append((long) d);
            else sb.append(d);
        } else if (o instanceof Enum<?> e) {
            quote(sb, e.name());
        } else if (o instanceof Map<?, ?> m) {
            sb.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> e : m.entrySet()) {
                if (!first) sb.append(',');
                first = false;
                quote(sb, String.valueOf(e.getKey()));
                sb.append(':');
                w(sb, e.getValue());
            }
            sb.append('}');
        } else if (o instanceof Iterable<?> it) {
            sb.append('[');
            boolean first = true;
            for (Object x : it) {
                if (!first) sb.append(',');
                first = false;
                w(sb, x);
            }
            sb.append(']');
        } else if (o instanceof int[] arr) {
            sb.append('[');
            for (int k = 0; k < arr.length; k++) {
                if (k > 0) sb.append(',');
                sb.append(arr[k]);
            }
            sb.append(']');
        } else if (o instanceof Object[] arr) {
            sb.append('[');
            for (int k = 0; k < arr.length; k++) {
                if (k > 0) sb.append(',');
                w(sb, arr[k]);
            }
            sb.append(']');
        } else if (o instanceof Record r) {
            sb.append('{');
            RecordComponent[] comps = r.getClass().getRecordComponents();
            for (int k = 0; k < comps.length; k++) {
                if (k > 0) sb.append(',');
                quote(sb, comps[k].getName());
                sb.append(':');
                try {
                    var acc = comps[k].getAccessor();
                    acc.setAccessible(true);
                    w(sb, acc.invoke(r));
                } catch (ReflectiveOperationException ex) {
                    throw new JsonException("Cannot read record component " + comps[k].getName());
                }
            }
            sb.append('}');
        } else {
            throw new JsonException("Cannot serialize " + o.getClass().getName());
        }
    }

    private static void quote(StringBuilder sb, String s) {
        sb.append('"');
        for (int k = 0; k < s.length(); k++) {
            char c = s.charAt(k);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        sb.append('"');
    }
}
