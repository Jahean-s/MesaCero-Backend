package mx.edu.mesacero.config;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.SQLException;
import java.util.logging.Level;
import java.util.logging.Logger;
import mx.edu.mesacero.dao.UsuarioDAO;
import mx.edu.mesacero.http.Api;
import mx.edu.mesacero.model.Usuario;
import mx.edu.mesacero.security.Permisos;
import mx.edu.mesacero.security.SesionService;

/**
 * Protege /api/admin/*:
 *  1. Normaliza la ruta (servletPath + pathInfo) y rechaza "..", "%", ";".
 *  2. Con Bearer: valida el token, consulta el usuario en la BD (activo y rol vigente) y aplica {@link Permisos}.
 *  3. X-Admin-Key: llave de demostración, válida SOLO para crear la primera cuenta (POST /api/admin/usuarios)
 *     y solo mientras no exista ningún administrador activo.
 */
@WebFilter(urlPatterns = "/api/admin/*")
public class AdminFilter implements Filter {
    private static final Logger LOG = Logger.getLogger(AdminFilter.class.getName());
    private final UsuarioDAO usuarios = new UsuarioDAO();

    @Override public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;
        if ("OPTIONS".equals(request.getMethod())) { chain.doFilter(req, res); return; }

        String recurso = Permisos.recurso(request.getServletPath(), request.getPathInfo());
        if (recurso == null) { Api.error(response, 403, "Ruta no permitida"); return; }

        try {
            if (SesionService.traeBearer(request)) {
                Usuario u = SesionService.autenticar(request);
                if (u == null) { Api.error(response, 401, "Sesión inválida o expirada"); return; }
                if (!Permisos.permitido(u.rol, request.getMethod(), recurso)) {
                    Api.error(response, 403, "Tu rol no tiene permiso para esta operación");
                    return;
                }
                request.setAttribute("auth.userId", u.id);
                request.setAttribute("auth.rol", u.rol);
                request.setAttribute("auth.nombre", u.nombre);
                chain.doFilter(req, res);
                return;
            }

            String expected = System.getenv("API_ADMIN_KEY");
            String supplied = request.getHeader("X-Admin-Key");
            if (expected != null && expected.length() >= 24 && supplied != null
                    && MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                                             supplied.getBytes(StandardCharsets.UTF_8))) {
                boolean crearUsuario = "POST".equals(request.getMethod()) && "usuarios".equals(recurso)
                        && (request.getPathInfo() == null || request.getPathInfo().equals("/usuarios")
                            || request.getPathInfo().equals("/usuarios/"));
                if (crearUsuario && usuarios.contarAdministradoresActivos() == 0) {
                    request.setAttribute("auth.userId", -1L);
                    request.setAttribute("auth.rol", Permisos.ADMIN);
                    request.setAttribute("auth.viaAdminKey", Boolean.TRUE);
                    chain.doFilter(req, res);
                    return;
                }
                Api.error(response, 403, "X-Admin-Key solo sirve para crear la primera cuenta de administrador");
                return;
            }
            Api.error(response, 401, "Acceso restringido: inicia sesión");
        } catch (SQLException ex) {
            LOG.log(Level.SEVERE, "No se pudo validar la sesión", ex);
            Api.error(response, 500, "Error interno del servidor");
        }
    }
}
