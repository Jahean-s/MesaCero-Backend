package mx.edu.mesacero.security;

import jakarta.servlet.http.HttpServletRequest;
import java.sql.SQLException;
import mx.edu.mesacero.dao.UsuarioDAO;
import mx.edu.mesacero.model.Usuario;

/**
 * Autentica la petición: valida la firma/expiración del token y VUELVE A CONSULTAR al usuario en la BD.
 * El rol y el estado "activo" de la BD mandan; el rol que viaja dentro del token se ignora.
 */
public final class SesionService {
    private static final UsuarioDAO USUARIOS = new UsuarioDAO();

    private SesionService() {}

    /** @return el usuario vigente y activo, o null si no hay token, es inválido, o la cuenta ya no sirve. */
    public static Usuario autenticar(HttpServletRequest req) throws SQLException {
        String auth = req.getHeader("Authorization");
        if (auth == null || !auth.startsWith("Bearer ")) return null;
        TokenService.Claims claims = TokenService.verify(auth.substring(7).trim());
        if (claims == null) return null;
        Usuario u = USUARIOS.buscarPorId(claims.userId());
        if (u == null || !Boolean.TRUE.equals(u.activo)) return null;
        return u;
    }

    public static boolean traeBearer(HttpServletRequest req) {
        String auth = req.getHeader("Authorization");
        return auth != null && auth.startsWith("Bearer ");
    }
}
