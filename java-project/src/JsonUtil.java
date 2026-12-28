import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Beginner-friendly zero-dependency JSON parser, formatter, and atomic File I/O helper.
 * Uses pure Java so the project needs no external JAR files.
 */
public class JsonUtil {

    public static final Path DATA_DIR = Paths.get("data").toAbsolutePath().normalize();
    public static final Path UPLOAD_DIR = DATA_DIR.resolve("uploads").normalize();

    public static void ensureDirs() throws IOException {
        Files.createDirectories(DATA_DIR);
        Files.createDirectories(UPLOAD_DIR);
    }

    // Safe atomic file write: write to temp file first, then replace target atomically
    public static void writeFile(String filename, String content) throws IOException {
        ensureDirs();
        Path target = DATA_DIR.resolve(filename).normalize();
        if (!target.startsWith(DATA_DIR)) throw new IOException("Invalid path: " + filename);
        Path tmp = DATA_DIR.resolve(filename + ".tmp");
        Files.writeString(tmp, content, StandardCharsets.UTF_8);
        try {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static String readFile(String filename, String fallback) throws IOException {
        ensureDirs();
        Path target = DATA_DIR.resolve(filename).normalize();
        if (!target.startsWith(DATA_DIR)) throw new IOException("Invalid path: " + filename);
        if (!Files.exists(target)) {
            writeFile(filename, fallback);
            return fallback;
        }
        String text = Files.readString(target, StandardCharsets.UTF_8).trim();
        return text.isEmpty() ? fallback : text;
    }

    public static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    public static String q(String s) {
        return "\"" + esc(s) + "\"";
    }

    public static String csvCell(String s) {
        if (s == null) s = "";
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) {
            s = "'" + s;
        }
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    // Simple recursive-descent JSON parser returning Map<String, Object>, List<Object>, String, Double, Boolean, or null
    public static Object parse(String json) {
        if (json == null || json.trim().isEmpty()) return null;
        return new Parser(json).parseValue();
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> asObj(Object o) {
        return o instanceof Map ? (Map<String, Object>) o : new LinkedHashMap<>();
    }

    @SuppressWarnings("unchecked")
    public static List<Object> asList(Object o) {
        return o instanceof List ? (List<Object>) o : new ArrayList<>();
    }

    public static String str(Map<String, Object> m, String key, String def) {
        Object v = m.get(key);
        return v == null ? def : String.valueOf(v);
    }

    public static int numInt(Map<String, Object> m, String key, int def) {
        Object v = m.get(key);
        if (v instanceof Number) return ((Number) v).intValue();
        try { return v == null ? def : (int) Math.floor(Double.parseDouble(String.valueOf(v))); }
        catch (Exception e) { return def; }
    }

    public static double numDbl(Map<String, Object> m, String key, double def) {
        Object v = m.get(key);
        if (v instanceof Number) return ((Number) v).doubleValue();
        try { return v == null ? def : Double.parseDouble(String.valueOf(v)); }
        catch (Exception e) { return def; }
    }

    public static boolean bool(Map<String, Object> m, String key, boolean def) {
        Object v = m.get(key);
        if (v instanceof Boolean) return (Boolean) v;
        return v == null ? def : Boolean.parseBoolean(String.valueOf(v));
    }

    private static class Parser {
        private final String s;
        private int i = 0;

        Parser(String s) { this.s = s; }

        void skipWs() {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        }

        Object parseValue() {
            skipWs();
            if (i >= s.length()) return null;
            char c = s.charAt(i);
            if (c == '{') return parseObject();
            if (c == '[') return parseArray();
            if (c == '"') return parseString();
            if (c == 't') { i += 4; return Boolean.TRUE; }
            if (c == 'f') { i += 5; return Boolean.FALSE; }
            if (c == 'n') { i += 4; return null; }
            return parseNumber();
        }

        Map<String, Object> parseObject() {
            Map<String, Object> map = new LinkedHashMap<>();
            i++; // {
            skipWs();
            if (i < s.length() && s.charAt(i) == '}') { i++; return map; }
            while (i < s.length()) {
                skipWs();
                String key = parseString();
                skipWs();
                if (i < s.length() && s.charAt(i) == ':') i++;
                Object val = parseValue();
                map.put(key, val);
                skipWs();
                if (i < s.length() && s.charAt(i) == ',') { i++; continue; }
                if (i < s.length() && s.charAt(i) == '}') { i++; break; }
            }
            return map;
        }

        List<Object> parseArray() {
            List<Object> list = new ArrayList<>();
            i++; // [
            skipWs();
            if (i < s.length() && s.charAt(i) == ']') { i++; return list; }
            while (i < s.length()) {
                list.add(parseValue());
                skipWs();
                if (i < s.length() && s.charAt(i) == ',') { i++; continue; }
                if (i < s.length() && s.charAt(i) == ']') { i++; break; }
            }
            return list;
        }

        String parseString() {
            StringBuilder sb = new StringBuilder();
            i++; // opening "
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == '"') break;
                if (c == '\\' && i < s.length()) {
                    char esc = s.charAt(i++);
                    if (esc == 'n') sb.append('\n');
                    else if (esc == 'r') sb.append('\r');
                    else if (esc == 't') sb.append('\t');
                    else if (esc == 'u' && i + 4 <= s.length()) {
                        sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                        i += 4;
                    } else sb.append(esc);
                } else {
                    sb.append(c);
                }
            }
            return sb.toString();
        }

        Number parseNumber() {
            int start = i;
            while (i < s.length()) {
                char c = s.charAt(i);
                if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') i++;
                else break;
            }
            String num = s.substring(start, i);
            try { return Double.parseDouble(num); }
            catch (Exception e) { return 0; }
        }
    }
}
