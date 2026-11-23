package mx.edu.mesacero.servlet;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import mx.edu.mesacero.config.DatabasePool;
import mx.edu.mesacero.dao.UsuarioDAO;
import mx.edu.mesacero.http.Api;
import mx.edu.mesacero.http.SqlErrors;
import mx.edu.mesacero.model.Usuario;
import mx.edu.mesacero.security.PasswordHasher;
import mx.edu.mesacero.security.PayloadCrypto;
import mx.edu.mesacero.security.RateLimiter;
import mx.edu.mesacero.security.RecuperacionService;
import mx.edu.mesacero.security.SesionService;
import mx.edu.mesacero.security.TokenService;

/**
 * Autenticación:
 * - GET  /api/auth/public-key      : llave pública RSA-OAEP (no sustituye a HTTPS; ver PayloadCrypto).
 * - POST /api/auth/register        : crea un CLIENTE (contraseña de 10 a 128 caracteres).
 * - POST /api/auth/login           : mismo 401 en cualquier fallo; 429 tras 5 fallos en 10 min por correo+IP.
 * - GET  /api/auth/me              : datos vigentes del usuario (se consulta la BD, no solo el token).
 * - POST /api/auth/forgot-password : respuesta idéntica exista o no el correo.
 * - POST /api/auth/reset-password  : token de un solo uso con vigencia de 30 minutos.
 */
@WebServlet("/api/auth/*")
public final class AuthServlet extends HttpServlet {
    private static final RateLimiter INTENTOS_LOGIN = new RateLimiter(5, 10 * 60_000L);
    private static final String CREDENCIALES_INVALIDAS = "Credenciales inválidas";
    private final UsuarioDAO usuarios = new UsuarioDAO();

    @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        String path = req.getPathInfo();
        if ("/public-key".equals(path)) {
            Api.send(res, 200, Map.of(
                    "algorithm", "RSA-OAEP",
                    "hash", "SHA-256",
                    "publicKey", PayloadCrypto.publicKeyBase64()));
            return;
        }
        if ("/me".equals(path)) {
            try {
                Usuario u = SesionService.autenticar(req);
                if (u == null) { Api.error(res, 401, "Sesión expirada o inválida"); return; }
                Map<String, Object> out = new LinkedHashMap<>();
                out.put("id", u.id);
                out.put("nombre", u.nombre);
                out.put("correo", u.correo);
                out.put("telefono", u.telefono);
                out.put("rol", u.rol);
                Api.send(res, 200, out);
            } catch (SQLException ex) { SqlErrors.handle(res, ex); }
            return;
        }
        Api.error(res, 404, "Ruta de autenticación no encontrada");
    }

    @Override protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        String path = req.getPathInfo();
        if ("/login".equals(path)) handleLogin(req, res);
        else if ("/register".equals(path)) handleRegister(req, res);
        else if ("/forgot-password".equals(path)) handleForgot(req, res);
        else if ("/reset-password".equals(path)) handleReset(req, res);
        else Api.error(res, 404, "Ruta de autenticación no encontrada");
    }

    private void handleLogin(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            JsonNode body = Api.body(req);
            String identificador = textOrNull(body, "identificador");
            if (identificador == null) identificador = textOrNull(body, "correo");
            if (identificador == null) identificador = textOrNull(body, "telefono");
            if (identificador == null || identificador.isBlank()) {
                throw new Api.BadRequest(400, "Indica correo o teléfono");
            }
            String password = PayloadCrypto.resolvePassword(body);
            String idTrim = identificador.trim();
            // IP directa de la conexión. Detrás de un proxy inverso todos compartirían IP: ver docs/SEGURIDAD.md.
            String clave = idTrim.toLowerCase(Locale.ROOT) + "|" + req.getRemoteAddr();

            if (INTENTOS_LOGIN.bloqueado(clave)) {
                res.setHeader("Retry-After", String.valueOf(INTENTOS_LOGIN.segundosRestantes(clave)));
                Api.error(res, 429, "Demasiados intentos fallidos. Espera unos minutos e inténtalo de nuevo");
                return;
            }

            UsuarioDAO.Credencial cred = idTrim.length() > 180 ? null : usuarios.buscarCredencial(idTrim);
            boolean ok;
            if (cred == null) {
                PasswordHasher.verificarFalso(password); // iguala el tiempo con el caso "usuario existe"
                ok = false;
            } else {
                ok = PasswordHasher.verify(password, cred.passwordHash()) && cred.activo();
            }
            if (!ok) {
                INTENTOS_LOGIN.registrar(clave);
                Api.error(res, 401, CREDENCIALES_INVALIDAS); // mismo código y mensaje: cuenta inexistente, clave mala o desactivada
                return;
            }
            INTENTOS_LOGIN.limpiar(clave);
            String token = TokenService.issue(cred.id(), cred.nombre(), cred.rol());
            Map<String, Object> user = new LinkedHashMap<>();
            user.put("id", cred.id());
            user.put("nombre", cred.nombre());
            user.put("correo", cred.correo());
            user.put("telefono", cred.telefono());
            user.put("rol", cred.rol());
            Api.send(res, 200, Map.of("token", token, "usuario", user));
        } catch (Api.BadRequest ex) {
            Api.error(res, ex.status, ex.getMessage());
        } catch (SQLException ex) {
            SqlErrors.handle(res, ex);
        }
    }

    private void handleRegister(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            JsonNode body = Api.body(req);
            String nombre = textOrNull(body, "nombre");
            String correo = textOrNull(body, "correo");
            String telefono = textOrNull(body, "telefono");
            if (nombre == null || nombre.trim().length() < 2 || nombre.trim().length() > 120) {
                throw new Api.BadRequest(400, "Indica un nombre válido (2 a 120 caracteres)");
            }
            if ((correo == null || correo.isBlank()) && (telefono == null || telefono.isBlank())) {
                throw new Api.BadRequest(400, "Indica al menos correo o teléfono");
            }
            if (telefono != null && telefono.length() > 25) throw new Api.BadRequest(400, "Teléfono demasiado largo");
            if (correo == null || correo.isBlank()) {
                String digits = telefono.replaceAll("[^0-9]", "");
                correo = "tel_" + (digits.isEmpty() ? System.currentTimeMillis() : digits) + "@mesacero.local";
            }
            if (correo.trim().length() > 180) throw new Api.BadRequest(400, "Correo demasiado largo");
            String password = PayloadCrypto.resolvePassword(body);
            String problema = PasswordHasher.validarPolitica(password);
            if (problema != null) throw new Api.BadRequest(400, problema);
            String hash = PasswordHasher.hash(password);

            long id;
            try (Connection conn = DatabasePool.conexion();
                 PreparedStatement stmt = conn.prepareStatement(
                         "INSERT INTO mesacero.usuarios(rol_id, nombre, correo, telefono, password_hash) "
                         + "VALUES ((SELECT id FROM mesacero.roles WHERE nombre = 'cliente'), ?, ?, ?, ?) "
                         + "RETURNING id")) {
                stmt.setString(1, nombre.trim());
                stmt.setString(2, correo.trim());
                stmt.setString(3, telefono == null || telefono.isBlank() ? null : telefono.trim());
                stmt.setString(4, hash);
                try (ResultSet rs = stmt.executeQuery()) {
                    rs.next();
                    id = rs.getLong(1);
                }
            }
            String rol = "cliente";
            String token = TokenService.issue(id, nombre.trim(), rol);
            Map<String, Object> user = new LinkedHashMap<>();
            user.put("id", id);
            user.put("nombre", nombre.trim());
            user.put("correo", correo.trim());
            user.put("telefono", telefono == null || telefono.isBlank() ? null : telefono.trim());
            user.put("rol", rol);
            Api.send(res, 201, Map.of("token", token, "usuario", user));
        } catch (Api.BadRequest ex) {
            Api.error(res, ex.status, ex.getMessage());
        } catch (SQLException ex) {
            SqlErrors.handle(res, ex);
        }
    }

    private void handleForgot(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            JsonNode body = Api.body(req);
            String correo = textOrNull(body, "correo");
            if (correo == null || correo.isBlank() || correo.length() > 180) {
                throw new Api.BadRequest(400, "Indica tu correo");
            }
            RecuperacionService.solicitar(correo, req.getRemoteAddr());
            Api.send(res, 200, Map.of("mensaje",
                    "Si el correo está registrado, recibirás un enlace para restablecer tu contraseña"));
        } catch (Api.BadRequest ex) {
            Api.error(res, ex.status, ex.getMessage());
        }
    }

    private void handleReset(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            JsonNode body = Api.body(req);
            String token = textOrNull(body, "token");
            String password = PayloadCrypto.resolvePassword(body);
            String problema = PasswordHasher.validarPolitica(password);
            if (problema != null) throw new Api.BadRequest(400, problema);
            if (!RecuperacionService.formatoTokenValido(token)
                    || !usuarios.restablecerContrasena(PasswordHasher.sha256Hex(token), PasswordHasher.hash(password))) {
                throw new Api.BadRequest(400, "El enlace es inválido, ya se usó o venció");
            }
            Api.send(res, 200, Map.of("mensaje", "Contraseña actualizada. Ya puedes iniciar sesión"));
        } catch (Api.BadRequest ex) {
            Api.error(res, ex.status, ex.getMessage());
        } catch (SQLException ex) {
            SqlErrors.handle(res, ex);
        }
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode child = node.get(field);
        return (child != null && child.isTextual()) ? child.asText() : null;
    }
}
