package mx.edu.mesacero.security;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.MGF1ParameterSpec;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import mx.edu.mesacero.http.Api;

/**
 * Cifrado asimétrico RSA-OAEP (SHA-256) para proteger la contraseña en tránsito
 * desde el formulario de login/registro del frontend hacia el Servlet.
 *
 * LÍMITES (importante): esto NO sustituye a HTTPS. La llave pública se descarga por HTTP normal, así que
 * quien pueda alterar el tráfico puede cambiarla; y un texto cifrado capturado se puede reenviar (replay)
 * porque no lleva nonce ni marca de tiempo. Sirve para que la contraseña no viaje en claro en logs o
 * proxies intermedios. La protección real en producción es TLS en Tomcat o en un proxy inverso.
 */
public final class PayloadCrypto {
    private static final KeyPair KEY_PAIR = generateKeyPair();
    private static final OAEPParameterSpec OAEP_SHA256 = new OAEPParameterSpec(
            "SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT);

    private PayloadCrypto() {}

    /** Solo para pruebas con curl: ALLOW_PLAINTEXT_PASSWORD=true. No usar en producción. */
    public static boolean permitirTextoPlano() {
        return "true".equalsIgnoreCase(System.getenv("ALLOW_PLAINTEXT_PASSWORD"));
    }

    private static KeyPair generateKeyPair() {
        try {
            KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(2048);
            return gen.generateKeyPair();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("No se pudo inicializar el par de llaves RSA", ex);
        }
    }

    /** Llave pública en formato X.509/SPKI Base64 compatible con Web Crypto API (crypto.subtle). */
    public static String publicKeyBase64() {
        return Base64.getEncoder().encodeToString(KEY_PAIR.getPublic().getEncoded());
    }

    /** Descifra una contraseña cifrada con RSA-OAEP SHA-256 y codificada en Base64. */
    public static String decrypt(String encryptedBase64) throws Api.BadRequest {
        try {
            byte[] cipherBytes = Base64.getDecoder().decode(encryptedBase64);
            Cipher cipher = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");
            cipher.init(Cipher.DECRYPT_MODE, KEY_PAIR.getPrivate(), OAEP_SHA256);
            byte[] plain = cipher.doFinal(cipherBytes);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException | GeneralSecurityException ex) {
            throw new Api.BadRequest(400, "No se pudo descifrar la contraseña; recarga la página e intenta de nuevo");
        }
    }

    /** Obtiene la contraseña desde 'encryptedPassword' (preferido) o 'password' (respaldo). */
    public static String resolvePassword(JsonNode body) throws Api.BadRequest {
        JsonNode enc = body.get("encryptedPassword");
        if (enc != null && enc.isTextual() && !enc.asText().isBlank()) {
            return decrypt(enc.asText().trim());
        }
        JsonNode plain = body.get("password");
        if (plain != null && plain.isTextual() && !plain.asText().isEmpty()) {
            if (!permitirTextoPlano()) {
                throw new Api.BadRequest(400, "Envía la contraseña cifrada en encryptedPassword");
            }
            return plain.asText();
        }
        throw new Api.BadRequest(400, "Indica encryptedPassword" + (permitirTextoPlano() ? " o password" : ""));
    }
}
