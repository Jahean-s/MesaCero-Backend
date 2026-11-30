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
import mx.edu.mesacero.config.DatabasePool;
import java.sql.*;

/**
 * Tokens de sesión firmados con HMAC-SHA256 (sin estado).
 */
public final class TokenService {
    private static final long TTL_SECONDS = 12L * 3600L;
    private static final byte[] SECRET = initSecret();
    private static final Base64.Encoder B64_URL = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64_URL_DEC = Base64.getUrlDecoder();

    private TokenService() {}

    private static byte[] initSecret() {
        String env = System.getenv("API_TOKEN_SECRET");
        if (env != null && env.length() >= 32) {
            return env.getBytes(StandardCharsets.UTF_8);
        }
        throw new IllegalStateException("Configura API_TOKEN_SECRET de al menos 32 caracteres");
    }

    public static String issue(long userId, String nombre, String rol) {
        try {
            long exp = Instant.now().getEpochSecond() + TTL_SECONDS;
            String header = B64_URL.encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
            String payloadJson = Api.JSON.writeValueAsString(Map.of(
                    "sub", userId,
                    "nombre", nombre,
                    "rol", rol,
                    "ver", version(userId,rol),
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
            if(node.path("ver").asInt(-1)!=version(userId,rol))return null;
            return new Claims(userId, nombre, rol, exp);
        } catch (Exception ex) {
            return null;
        }
    }

    private static int version(long id,String rol)throws SQLException{
        try(Connection c=DatabasePool.conexion();var q=c.prepareStatement("SELECT u.version_sesion FROM mesacero.usuarios u JOIN mesacero.roles r ON r.id=u.rol_id WHERE u.id=? AND u.activo AND r.nombre=?")){
            q.setLong(1,id);q.setString(2,rol);try(var rs=q.executeQuery()){if(!rs.next())throw new SQLException("Sesión inválida");return rs.getInt(1);}
        }
    }
    private static byte[] hmacSha256(String data) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET, "HmacSHA256"));
        return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
    }

    public record Claims(long userId, String nombre, String rol, long exp) {}
}
