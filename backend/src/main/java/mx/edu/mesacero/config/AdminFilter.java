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
import java.util.Set;
import mx.edu.mesacero.security.TokenService;

/** Protege /api/admin/* mediante Bearer token de personal/admin o X-Admin-Key. */
@WebFilter(urlPatterns = "/api/admin/*")
public class AdminFilter implements Filter {
    private static final Set<String> ROLES_PERMITIDOS = Set.of("administrador", "mesero", "cajero");

    @Override public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;
        if ("OPTIONS".equals(request.getMethod())) { chain.doFilter(req, res); return; }

        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            TokenService.Claims claims = TokenService.verify(authHeader.substring(7).trim());
            if (claims != null && ROLES_PERMITIDOS.contains(claims.rol())) {
                request.setAttribute("auth.userId", claims.userId());
                request.setAttribute("auth.rol", claims.rol());
                chain.doFilter(req, res);
                return;
            }
            response.sendError(401, "Token inválido o sin permisos");
            return;
        }

        String expected = System.getenv("API_ADMIN_KEY");
        String supplied = request.getHeader("X-Admin-Key");
        if (expected != null && expected.length() >= 24 && supplied != null
                && MessageDigest.isEqual(
                        expected.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8))) {
            chain.doFilter(req, res);
            return;
        }

        response.sendError(401, "Acceso restringido: inicia sesión o envía X-Admin-Key");
    }
}
