package mx.edu.mesacero.servlet;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Map;
import java.util.regex.Pattern;
import mx.edu.mesacero.dao.UsuarioDAO;
import mx.edu.mesacero.http.Api;
import mx.edu.mesacero.model.Usuario;
import mx.edu.mesacero.security.PasswordHasher;
import mx.edu.mesacero.security.PayloadCrypto;
import mx.edu.mesacero.security.Permisos;

/**
 * CRUD de usuarios (solo administrador; lo impone AdminFilter con la matriz de permisos).
 * Nunca devuelve el hash. Un administrador no puede borrarse, desactivarse ni quitarse el rol a sí mismo,
 * y tampoco se puede dejar al sistema sin administrador activo.
 */
@WebServlet("/api/admin/usuarios/*")
public final class UsuariosServlet extends BaseServlet {
    private static final Pattern CORREO = Pattern.compile("^[^@\\s]{1,64}@[^@\\s]+\\.[^@\\s]+$");
    private final UsuarioDAO dao = new UsuarioDAO();

    private static long yo(HttpServletRequest req) {
        Object id = req.getAttribute("auth.userId");
        return id instanceof Long l ? l : -1L;
    }

    @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            Long id = optionalId(req);
            if (id != null) {
                Usuario u = dao.buscarPorId(id);
                if (u == null) Api.error(res, 404, "Usuario no encontrado");
                else Api.send(res, 200, u);
            } else {
                int limit = Api.pageParam(req.getParameter("limit"), 50, 100);
                int offset = Api.pageParam(req.getParameter("offset"), 0, 1_000_000);
                Api.send(res, 200, Map.of("datos", dao.listar(limit, offset), "limit", limit, "offset", offset));
            }
        } catch (Exception ex) { handleError(res, ex); }
    }

    @Override protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            if (optionalId(req) != null) throw new Api.BadRequest(405, "POST se envía a la colección, sin ID");
            JsonNode body = Api.body(req);
            Usuario u = readModel(body, Usuario.class);
            validar(u, true);
            u.passwordHash = hashDe(body, true);
            Usuario creado = dao.crear(u);
            res.setHeader("Location", req.getRequestURI() + "/" + creado.id);
            Api.send(res, 201, creado);
        } catch (Exception ex) { handleError(res, ex); }
    }

    @Override protected void doPut(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            long id = requiredId(req);
            JsonNode body = Api.body(req);
            Usuario cambios = readModel(body, Usuario.class);
            validar(cambios, false);
            cambios.passwordHash = hashDe(body, false);

            Usuario actual = dao.buscarPorId(id);
            if (actual == null) { Api.error(res, 404, "Usuario no encontrado"); return; }
            boolean desactiva = Boolean.FALSE.equals(cambios.activo) && Boolean.TRUE.equals(actual.activo);
            boolean quitaRol = cambios.rol != null && !cambios.rol.equals(actual.rol);
            if (id == yo(req) && (desactiva || (quitaRol && Permisos.ADMIN.equals(actual.rol)))) {
                throw new Api.BadRequest(409, "Un administrador no puede desactivarse ni quitarse el rol a sí mismo");
            }
            if (Permisos.ADMIN.equals(actual.rol) && Boolean.TRUE.equals(actual.activo)
                    && (desactiva || quitaRol) && dao.contarAdministradoresActivos() <= 1) {
                throw new Api.BadRequest(409, "No se puede dejar el sistema sin un administrador activo");
            }
            Usuario actualizado = dao.actualizar(id, cambios);
            if (actualizado == null) Api.error(res, 404, "Usuario no encontrado");
            else Api.send(res, 200, actualizado);
        } catch (Exception ex) { handleError(res, ex); }
    }

    @Override protected void doPatch(HttpServletRequest req, HttpServletResponse res) throws IOException {
        doPut(req, res);
    }

    @Override protected void doDelete(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            long id = requiredId(req);
            if (id == yo(req)) throw new Api.BadRequest(409, "Un administrador no puede borrarse a sí mismo");
            Usuario actual = dao.buscarPorId(id);
            if (actual == null) { Api.error(res, 404, "Usuario no encontrado"); return; }
            if (Permisos.ADMIN.equals(actual.rol) && Boolean.TRUE.equals(actual.activo)
                    && dao.contarAdministradoresActivos() <= 1) {
                throw new Api.BadRequest(409, "No se puede dejar el sistema sin un administrador activo");
            }
            if (dao.eliminar(id)) res.setStatus(204);
            else Api.error(res, 404, "Usuario no encontrado");
        } catch (Exception ex) { handleError(res, ex); }
    }

    /** En alta (crear=true) nombre, correo y rol son obligatorios; en cambios solo se validan los que lleguen. */
    private static void validar(Usuario u, boolean crear) throws Api.BadRequest {
        if (u.nombre != null) {
            u.nombre = u.nombre.trim();
            if (u.nombre.length() < 2 || u.nombre.length() > 120) throw new Api.BadRequest(400, "El nombre debe tener de 2 a 120 caracteres");
        } else if (crear) throw new Api.BadRequest(400, "El nombre es obligatorio");
        if (u.correo != null) {
            u.correo = u.correo.trim().toLowerCase(java.util.Locale.ROOT);
            if (u.correo.length() > 180 || !CORREO.matcher(u.correo).matches()) throw new Api.BadRequest(400, "Correo inválido");
        } else if (crear) throw new Api.BadRequest(400, "El correo es obligatorio");
        if (u.telefono != null) {
            u.telefono = u.telefono.trim();
            if (u.telefono.length() > 25) throw new Api.BadRequest(400, "Teléfono demasiado largo (máximo 25)");
            if (u.telefono.isEmpty()) u.telefono = null;
        }
        if (u.rol != null) {
            if (!Permisos.ROLES_VALIDOS.contains(u.rol)) {
                throw new Api.BadRequest(400, "Rol inválido. Opciones: cliente, mesero, cajero, administrador");
            }
        } else if (crear) throw new Api.BadRequest(400, "El rol es obligatorio (cliente, mesero, cajero o administrador)");
    }

    /** Contraseña (cifrada o, solo con ALLOW_PLAINTEXT_PASSWORD, en claro) → hash PBKDF2; null si no vino y no es obligatoria. */
    private static String hashDe(JsonNode body, boolean obligatoria) throws Api.BadRequest {
        boolean viene = body.hasNonNull("encryptedPassword") || body.hasNonNull("password");
        if (!viene) {
            if (obligatoria) throw new Api.BadRequest(400, "La contraseña es obligatoria");
            return null;
        }
        String plana = PayloadCrypto.resolvePassword(body);
        String problema = PasswordHasher.validarPolitica(plana);
        if (problema != null) throw new Api.BadRequest(400, problema);
        return PasswordHasher.hash(plana);
    }
}
