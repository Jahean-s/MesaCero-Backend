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
import java.util.Map;
import mx.edu.mesacero.config.DatabasePool;
import mx.edu.mesacero.http.Api;
import mx.edu.mesacero.http.SqlErrors;
import mx.edu.mesacero.security.PasswordHasher;
import mx.edu.mesacero.security.PayloadCrypto;
import mx.edu.mesacero.security.TokenService;

/**
 * Autenticación y capa de encriptación:
 * - GET  /api/auth/public-key : entrega llave pública RSA-OAEP para cifrar contraseñas al enviarlas.
 * - POST /api/auth/register   : descifra contraseña, la hashea con PBKDF2 y crea usuario en PostgreSQL.
 * - POST /api/auth/login      : descifra contraseña, verifica hash PBKDF2 y emite token HMAC-SHA256.
 * - GET  /api/auth/me         : valida Bearer token y retorna datos de sesión.
 */
@WebServlet("/api/auth/*")
public final class AuthServlet extends HttpServlet {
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
            String auth = req.getHeader("Authorization");
            if (auth == null || !auth.startsWith("Bearer ")) {
                Api.error(res, 401, "Falta token de autorización");
                return;
            }
            TokenService.Claims claims = TokenService.verify(auth.substring(7).trim());
            if (claims == null) {
                Api.error(res, 401, "Sesión expirada o token inválido");
                return;
            }
            Api.send(res, 200, Map.of(
                    "id", claims.userId(),
                    "nombre", claims.nombre(),
                    "rol", claims.rol()));
            return;
        }
        Api.error(res, 404, "Ruta de autenticación no encontrada");
    }

    @Override protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        String path = req.getPathInfo();
        if ("/login".equals(path)) {
            handleLogin(req, res);
        } else if ("/register".equals(path)) {
            handleRegister(req, res);
        } else {
            Api.error(res, 404, "Ruta de autenticación no encontrada");
        }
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

            try (Connection conn = DatabasePool.conexion();
                 PreparedStatement stmt = conn.prepareStatement(
                         "SELECT u.id, u.nombre, u.correo, u.telefono, u.password_hash, u.activo, r.nombre AS rol "
                         + "FROM mesacero.usuarios u "
                         + "JOIN mesacero.roles r ON r.id = u.rol_id "
                         + "WHERE lower(btrim(u.correo)) = lower(?) OR btrim(coalesce(u.telefono, '')) = ? "
                         + "LIMIT 1")) {
                stmt.setString(1, idTrim);
                stmt.setString(2, idTrim);
                try (ResultSet rs = stmt.executeQuery()) {
                    if (!rs.next()) {
                        Api.error(res, 401, "Credenciales inválidas");
                        return;
                    }
                    if (!rs.getBoolean("activo")) {
                        Api.error(res, 403, "Cuenta desactivada");
                        return;
                    }
                    String storedHash = rs.getString("password_hash");
                    if (!PasswordHasher.verify(password, storedHash)) {
                        Api.error(res, 401, "Credenciales inválidas");
                        return;
                    }
                    long id = rs.getLong("id");
                    String nombre = rs.getString("nombre");
                    String rol = rs.getString("rol");
                    String token = TokenService.issue(id, nombre, rol);

                    Map<String, Object> user = new LinkedHashMap<>();
                    user.put("id", id);
                    user.put("nombre", nombre);
                    user.put("correo", rs.getString("correo"));
                    user.put("telefono", rs.getString("telefono"));
                    user.put("rol", rol);
                    Api.send(res, 200, Map.of("token", token, "usuario", user));
                }
            }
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
            if (correo == null || correo.isBlank()) {
                String digits = telefono.replaceAll("[^0-9]", "");
                correo = "tel_" + (digits.isEmpty() ? System.currentTimeMillis() : digits) + "@mesacero.local";
            }
            String password = PayloadCrypto.resolvePassword(body);
            if (password.length() < 6 || password.length() > 128) {
                throw new Api.BadRequest(400, "La contraseña debe tener entre 6 y 128 caracteres");
            }
            String hash = PasswordHasher.hash(password);

            long id;
            try (Connection conn = DatabasePool.conexion();
                 PreparedStatement stmt = conn.prepareStatement(
                         "INSERT INTO mesacero.usuarios(rol_id, nombre, correo, telefono, password_hash) "
                         + "VALUES ((SELECT id FROM mesacero.roles WHERE nombre = 'cliente'), ?, ?, ?, ?) "
                         + "RETURNING id")) {
                stmt.setString(1, nombre.trim());
                stmt.setString(2, correo.trim());
                stmt.setString(3, telefono == null ? null : telefono.trim());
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
            user.put("telefono", telefono == null ? null : telefono.trim());
            user.put("rol", rol);
            Api.send(res, 201, Map.of("token", token, "usuario", user));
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
