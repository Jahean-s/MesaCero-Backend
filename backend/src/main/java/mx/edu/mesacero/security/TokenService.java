package mx.edu.mesacero.security;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import mx.edu.mesacero.http.Api;

/**
 * Tokens de sesión firmados con HMAC-SHA256 (sin estado).
 */
public final class TokenService {
    private static final long TTL_SECONDS = 12L * 3600L;
    private static final byte[] SECRET = initSecret();
    private static final Base64.Encoder B64_URL = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64_URL_DEC = Base64.getUrlDecoder();

    private TokenService() {}

    private static final java.util.logging.Logger LOG = java.util.logging.Logger.getLogger(TokenService.class.getName());
    private static boolean secretoDeEntorno;

    /** Fuerza la inicialización al arrancar para que el aviso salga en el log de inicio. */
    public static void init() { LOG.fine("TokenService listo; secreto de entorno=" + secretoDeEntorno); }

    private static byte[] initSecret() {
        String env = System.getenv("API_TOKEN_SECRET");
        if (env != null && env.length() >= 32) {
            secretoDeEntorno = true;
            return env.getBytes(StandardCharsets.UTF_8);
        }
        LOG.severe("API_TOKEN_SECRET no está definido o tiene menos de 32 caracteres: se usa un secreto aleatorio "
                + "en memoria. Los tokens dejarán de valer al reiniciar Tomcat. Define una llave de 32+ caracteres.");
        byte[] random = new byte[32];
        new SecureRandom().nextBytes(random);
        return random;
    }

    public static String issue(long userId, String nombre, String rol) {
        try {
            long exp = Instant.now().getEpochSecond() + TTL_SECONDS;
            String header = B64_URL.encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
            String payloadJson = Api.JSON.writeValueAsString(Map.of(
                    "sub", userId,
                    "nombre", nombre,
                    "rol", rol,
                    "exp", exp));
            String payload = B64_URL.encodeToString(payloadJson.getBytes(StandardCharsets.UTF_8));
            String signingInput = header + "." + payload;
            String sig = B64_URL.encodeToString(hmacSha256(signingInput));
            return signingInput + "." + sig;
        } catch (Exception ex) {
            throw new IllegalStateException("No se pudo firmar el token de sesión", ex);
        }
    }

    public static Claims verify(String token) {
        if (token == null || token.isBlank()) return null;
        String[] parts = token.split("\\.");
        if (parts.length != 3) return null;
        try {
            String signingInput = parts[0] + "." + parts[1];
            byte[] expectedSig = hmacSha256(signingInput);
            byte[] actualSig = B64_URL_DEC.decode(parts[2]);
            if (!MessageDigest.isEqual(expectedSig, actualSig)) return null;

            byte[] payloadBytes = B64_URL_DEC.decode(parts[1]);
            JsonNode node = Api.JSON.readTree(payloadBytes);
            long exp = node.path("exp").asLong(0);
            if (exp <= Instant.now().getEpochSecond()) return null;

            long userId = node.path("sub").asLong(0);
            String nombre = node.path("nombre").asText("");
            String rol = node.path("rol").asText("");
            if (userId <= 0 || rol.isBlank()) return null;
            return new Claims(userId, nombre, rol, exp);
        } catch (Exception ex) {
            return null;
        }
    }

    private static byte[] hmacSha256(String data) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET, "HmacSHA256"));
        return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
    }

    public record Claims(long userId, String nombre, String rol, long exp) {}
}
