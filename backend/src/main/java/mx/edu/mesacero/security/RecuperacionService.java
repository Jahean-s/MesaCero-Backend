package mx.edu.mesacero.security;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;
import mx.edu.mesacero.dao.UsuarioDAO;

/**
 * Recuperación de contraseña. El trabajo real (buscar al usuario, guardar el hash del token y "enviar" el enlace)
 * se hace en segundo plano para que la respuesta HTTP tarde lo mismo exista o no el correo.
 * No hay servicio de correo: el enlace se imprime en el log del servidor (solo desarrollo).
 */
public final class RecuperacionService {
    private static final Logger LOG = Logger.getLogger(RecuperacionService.class.getName());
    public static final int MINUTOS_VIGENCIA = 30;
    private static final SecureRandom RNG = new SecureRandom();
    private static final UsuarioDAO USUARIOS = new UsuarioDAO();
    private static final RateLimiter LIMITE = new RateLimiter(3, 15 * 60_000L);
    private static ExecutorService hilo;

    private RecuperacionService() {}

    public static synchronized void iniciar() {
        if (hilo == null) hilo = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "mesacero-recuperacion");
            t.setDaemon(true);
            return t;
        });
    }

    public static synchronized void cerrar() {
        if (hilo != null) { hilo.shutdownNow(); hilo = null; }
    }

    /** Token aleatorio de 256 bits en base64url (43 caracteres). */
    public static String nuevoToken() {
        byte[] b = new byte[32];
        RNG.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    public static boolean formatoTokenValido(String token) {
        return token != null && token.matches("[A-Za-z0-9_-]{43}");
    }

    /** Programa la solicitud y regresa de inmediato. Nunca revela si el correo existe. */
    public static synchronized void solicitar(String correo, String ip) {
        iniciar();
        String clave = correo.trim().toLowerCase(java.util.Locale.ROOT) + "|" + ip;
        if (LIMITE.bloqueado(clave)) return; // se ignora en silencio: misma respuesta para el cliente
        LIMITE.registrar(clave);
        final String correoLimpio = correo.trim();
        hilo.submit(() -> {
            try {
                String token = nuevoToken();
                String hash = PasswordHasher.sha256Hex(token);
                if (USUARIOS.crearTokenRecuperacion(correoLimpio, hash, MINUTOS_VIGENCIA)) {
                    String base = System.getenv().getOrDefault("FRONTEND_URL", "http://localhost:4200");
                    if (!"false".equalsIgnoreCase(System.getenv("RECOVERY_LOG_LINK"))) {
                        LOG.warning("[DESARROLLO] Enlace de recuperación para " + correoLimpio + ": "
                                + base + "/restablecer-contrasena?token=" + token
                                + " (vence en " + MINUTOS_VIGENCIA + " min, un solo uso)");
                    }
                }
            } catch (Exception ex) {
                LOG.log(Level.SEVERE, "Fallo al generar el token de recuperación", ex);
            }
        });
    }
}
