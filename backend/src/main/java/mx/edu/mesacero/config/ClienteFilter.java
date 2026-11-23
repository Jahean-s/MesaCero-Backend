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
import java.sql.SQLException;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import mx.edu.mesacero.http.Api;
import mx.edu.mesacero.model.Usuario;
import mx.edu.mesacero.security.SesionService;

/** /api/cliente/*: cualquier usuario autenticado y activo; los datos siempre se filtran por el id del token. */
@WebFilter(urlPatterns = "/api/cliente/*")
public class ClienteFilter implements Filter {
    private static final Logger LOG = Logger.getLogger(ClienteFilter.class.getName());
    private static final Set<String> METODOS = Set.of("GET", "POST", "OPTIONS");

    @Override public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;
        if ("OPTIONS".equals(request.getMethod())) { chain.doFilter(req, res); return; }
        String ruta = (request.getServletPath() == null ? "" : request.getServletPath())
                + (request.getPathInfo() == null ? "" : request.getPathInfo());
        if (ruta.contains("..") || ruta.contains("%") || ruta.contains(";") || ruta.contains("//")) {
            Api.error(response, 403, "Ruta no permitida");
            return;
        }
        try {
            Usuario u = SesionService.autenticar(request);
            if (u == null) { Api.error(response, 401, "Inicia sesión para continuar"); return; }
            if (!METODOS.contains(request.getMethod())) { Api.error(response, 405, "Método no permitido"); return; }
            request.setAttribute("auth.userId", u.id);
            request.setAttribute("auth.rol", u.rol);
            request.setAttribute("auth.nombre", u.nombre);
            chain.doFilter(req, res);
        } catch (SQLException ex) {
            LOG.log(Level.SEVERE, "No se pudo validar la sesión", ex);
            Api.error(response, 500, "Error interno del servidor");
        }
    }
}
