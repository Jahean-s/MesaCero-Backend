package mx.edu.mesacero.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import mx.edu.mesacero.config.DatabasePool;
import mx.edu.mesacero.model.Usuario;

public class UsuarioDAO implements CrudDAO<Usuario> {
    private static final String SELECT =
            "SELECT u.id,u.rol_id,r.nombre AS rol,u.nombre,u.correo,u.telefono,u.activo,u.creado_en,u.actualizado_en "
            + "FROM mesacero.usuarios u JOIN mesacero.roles r ON r.id = u.rol_id ";

    /** Datos para verificar un login. Incluye el hash, por eso no es el POJO Usuario. */
    public record Credencial(long id, String nombre, String correo, String telefono,
                             String passwordHash, boolean activo, String rol) {}

    private Usuario map(ResultSet rs) throws SQLException {
        Usuario u = new Usuario();
        u.id = rs.getLong("id");
        u.rol_id = rs.getInt("rol_id");
        u.rol = rs.getString("rol");
        u.nombre = rs.getString("nombre");
        u.correo = rs.getString("correo");
        u.telefono = rs.getString("telefono");
        u.activo = rs.getBoolean("activo");
        var c = rs.getTimestamp("creado_en");
        u.creado_en = c != null ? c.toInstant().toString() : null;
        var a = rs.getTimestamp("actualizado_en");
        u.actualizado_en = a != null ? a.toInstant().toString() : null;
        return u;
    }

    @Override
    public List<Usuario> listar(int limit, int offset) throws SQLException {
        var list = new ArrayList<Usuario>();
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement(SELECT + "ORDER BY u.id LIMIT ? OFFSET ?")) {
            ps.setInt(1, limit);
            ps.setInt(2, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(map(rs));
            }
        }
        return list;
    }

    @Override
    public Usuario buscarPorId(long id) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement(SELECT + "WHERE u.id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    /** Requiere u.passwordHash ya calculado con PasswordHasher y u.rol con un nombre de rol válido. */
    @Override
    public Usuario crear(Usuario u) throws SQLException {
        String sql = "INSERT INTO mesacero.usuarios(rol_id,nombre,correo,telefono,password_hash,activo) "
                + "VALUES ((SELECT id FROM mesacero.roles WHERE nombre = ?),?,?,?,?,COALESCE(?,true)) RETURNING id";
        long id;
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, u.rol);
            ps.setString(2, u.nombre);
            ps.setString(3, u.correo);
            ps.setString(4, u.telefono);
            ps.setString(5, u.passwordHash);
            ps.setObject(6, u.activo);
            try (ResultSet rs = ps.executeQuery()) { rs.next(); id = rs.getLong(1); }
        }
        return buscarPorId(id);
    }

    /** Actualización parcial: lo que venga null se conserva. passwordHash null = no cambia la contraseña. */
    @Override
    public Usuario actualizar(long id, Usuario u) throws SQLException {
        String sql = "UPDATE mesacero.usuarios SET rol_id=COALESCE((SELECT id FROM mesacero.roles WHERE nombre = ?),rol_id), "
                + "nombre=COALESCE(?,nombre), correo=COALESCE(?,correo), telefono=COALESCE(?,telefono), "
                + "password_hash=COALESCE(?,password_hash), activo=COALESCE(?,activo) WHERE id=? RETURNING id";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, u.rol);
            ps.setString(2, u.nombre);
            ps.setString(3, u.correo);
            ps.setString(4, u.telefono);
            ps.setString(5, u.passwordHash);
            ps.setObject(6, u.activo);
            ps.setLong(7, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
            }
        }
        return buscarPorId(id);
    }

    @Override
    public boolean eliminar(long id) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM mesacero.usuarios WHERE id = ?")) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    public int contarAdministradoresActivos() throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT count(*) FROM mesacero.usuarios u JOIN mesacero.roles r ON r.id=u.rol_id "
                     + "WHERE r.nombre='administrador' AND u.activo");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    /** Búsqueda determinista para login: primero por correo; si no hay, por teléfono (el de menor id). */
    public Credencial buscarCredencial(String identificador) throws SQLException {
        String base = "SELECT u.id,u.nombre,u.correo,u.telefono,u.password_hash,u.activo,r.nombre AS rol "
                + "FROM mesacero.usuarios u JOIN mesacero.roles r ON r.id=u.rol_id WHERE ";
        try (Connection conn = DatabasePool.conexion()) {
            try (PreparedStatement ps = conn.prepareStatement(base + "lower(btrim(u.correo)) = lower(?) ORDER BY u.id LIMIT 1")) {
                ps.setString(1, identificador);
                try (ResultSet rs = ps.executeQuery()) { if (rs.next()) return credencial(rs); }
            }
            try (PreparedStatement ps = conn.prepareStatement(base + "btrim(coalesce(u.telefono,'')) = ? ORDER BY u.id LIMIT 1")) {
                ps.setString(1, identificador);
                try (ResultSet rs = ps.executeQuery()) { if (rs.next()) return credencial(rs); }
            }
        }
        return null;
    }

    private Credencial credencial(ResultSet rs) throws SQLException {
        return new Credencial(rs.getLong("id"), rs.getString("nombre"), rs.getString("correo"),
                rs.getString("telefono"), rs.getString("password_hash"), rs.getBoolean("activo"), rs.getString("rol"));
    }

    // ---------- Recuperación de contraseña (tabla tokens_recuperacion) ----------

    /** Si el correo es de una cuenta activa, invalida tokens previos y guarda el nuevo (solo su SHA-256). */
    public boolean crearTokenRecuperacion(String correo, String tokenHash, int minutosVigencia) throws SQLException {
        try (Connection conn = DatabasePool.conexion()) {
            conn.setAutoCommit(false);
            try {
                long uid;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id FROM mesacero.usuarios WHERE lower(btrim(correo)) = lower(?) AND activo")) {
                    ps.setString(1, correo);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) { conn.rollback(); return false; }
                        uid = rs.getLong(1);
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE mesacero.tokens_recuperacion SET usado_en = now() WHERE usuario_id = ? AND usado_en IS NULL")) {
                    ps.setLong(1, uid);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO mesacero.tokens_recuperacion(usuario_id,token_hash,expira_en) "
                        + "VALUES (?,?, now() + (? * interval '1 minute'))")) {
                    ps.setLong(1, uid);
                    ps.setString(2, tokenHash);
                    ps.setInt(3, minutosVigencia);
                    ps.executeUpdate();
                }
                conn.commit();
                return true;
            } catch (SQLException | RuntimeException ex) {
                conn.rollback();
                throw ex;
            }
        }
    }

    /** Consume el token (un solo uso, no vencido) y cambia la contraseña en la misma transacción. */
    public boolean restablecerContrasena(String tokenHash, String nuevoPasswordHash) throws SQLException {
        try (Connection conn = DatabasePool.conexion()) {
            conn.setAutoCommit(false);
            try {
                long uid;
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE mesacero.tokens_recuperacion SET usado_en = now() "
                        + "WHERE token_hash = ? AND usado_en IS NULL AND expira_en > now() RETURNING usuario_id")) {
                    ps.setString(1, tokenHash);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) { conn.rollback(); return false; }
                        uid = rs.getLong(1);
                    }
                }
                int filas;
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE mesacero.usuarios SET password_hash = ? WHERE id = ? AND activo")) {
                    ps.setString(1, nuevoPasswordHash);
                    ps.setLong(2, uid);
                    filas = ps.executeUpdate();
                }
                if (filas == 0) { conn.rollback(); return false; }
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE mesacero.tokens_recuperacion SET usado_en = now() WHERE usuario_id = ? AND usado_en IS NULL")) {
                    ps.setLong(1, uid);
                    ps.executeUpdate();
                }
                conn.commit();
                return true;
            } catch (SQLException | RuntimeException ex) {
                conn.rollback();
                throw ex;
            }
        }
    }
}
