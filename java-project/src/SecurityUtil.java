import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Password hashing, session tokens, guest tracking tokens, and backend admin key validation
public class SecurityUtil {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Map<String, Session> SESSIONS = new ConcurrentHashMap<>();

    public static class Session {
        public final String token;
        public final int userId;
        public final String role; // "admin" or "customer"

        public Session(String token, int userId, String role) {
            this.token = token;
            this.userId = userId;
            this.role = role;
        }
    }

    public static String getAdminAuthKey() {
        String env = System.getenv("ADMIN_AUTH_KEY");
        if (env != null && !env.trim().isEmpty()) {
            return env.trim();
        }
        return "dsa"; // default local key; override via ADMIN_AUTH_KEY env var
    }

    public static boolean safeEquals(String a, String b) {
        if (a == null || b == null) return false;
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8)
        );
    }

    public static String hashPassword(String password) {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        String saltB64 = Base64.getEncoder().encodeToString(salt);
        String digest = sha256(saltB64 + ":" + password);
        return saltB64 + ":" + digest;
    }

    public static boolean verifyPassword(String password, String storedHash) {
        if (storedHash == null || !storedHash.contains(":")) return false;
        String[] parts = storedHash.split(":", 2);
        String expected = sha256(parts[0] + ":" + password);
        return safeEquals(expected, parts[1]);
    }

    private static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (Exception e) {
            throw new RuntimeException("Hashing error", e);
        }
    }

    public static String randomHex(int byteLen) {
        byte[] buf = new byte[byteLen];
        RANDOM.nextBytes(buf);
        StringBuilder sb = new StringBuilder(byteLen * 2);
        for (byte b : buf) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    public static String createSession(int userId, String role) {
        String token = randomHex(24);
        SESSIONS.put(token, new Session(token, userId, role));
        return token;
    }

    public static Session getSession(String bearerHeader) {
        if (bearerHeader == null || !bearerHeader.startsWith("Bearer ")) return null;
        String token = bearerHeader.substring(7).trim();
        return token.isEmpty() ? null : SESSIONS.get(token);
    }

    public static void destroySession(String bearerHeader) {
        if (bearerHeader == null || !bearerHeader.startsWith("Bearer ")) return;
        SESSIONS.remove(bearerHeader.substring(7).trim());
    }
}
