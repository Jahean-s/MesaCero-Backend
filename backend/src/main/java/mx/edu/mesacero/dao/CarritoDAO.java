package mx.edu.mesacero.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import mx.edu.mesacero.config.DatabasePool;
import mx.edu.mesacero.model.Carrito;

public class CarritoDAO implements CrudDAO<Carrito> {
    private Carrito map(ResultSet rs) throws SQLException {
        Carrito c = new Carrito();
        c.id = rs.getLong("id");
        long uid = rs.getLong("usuario_id");
        c.usuario_id = rs.wasNull() ? null : uid;
        c.sesion_anonima_hash = rs.getString("sesion_anonima_hash");
        c.estado = rs.getString("estado");
        var cr = rs.getTimestamp("creado_en");
        c.creado_en = cr != null ? cr.toInstant().toString() : null;
        var a = rs.getTimestamp("actualizado_en");
        c.actualizado_en = a != null ? a.toInstant().toString() : null;
        return c;
    }

    @Override
    public List<Carrito> listar(int limit, int offset) throws SQLException {
        var list = new ArrayList<Carrito>();
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM mesacero.carritos ORDER BY id LIMIT ? OFFSET ?")) {
            ps.setInt(1, limit);
            ps.setInt(2, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(map(rs));
            }
        }
        return list;
    }

    @Override
    public Carrito buscarPorId(long id) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM mesacero.carritos WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public Carrito crear(Carrito c) throws SQLException {
        String sql = "INSERT INTO mesacero.carritos(usuario_id,sesion_anonima_hash,estado) VALUES (?,?,COALESCE(?,'abierto')) RETURNING *";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            if (c.usuario_id != null) ps.setLong(1, c.usuario_id); else ps.setNull(1, Types.BIGINT);
            ps.setString(2, c.sesion_anonima_hash);
            ps.setString(3, c.estado);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return map(rs);
            }
        }
    }

    @Override
    public Carrito actualizar(long id, Carrito c) throws SQLException {
        String sql = "UPDATE mesacero.carritos SET usuario_id=COALESCE(?,usuario_id), "
                + "sesion_anonima_hash=COALESCE(?,sesion_anonima_hash), estado=COALESCE(?,estado) WHERE id=? RETURNING *";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            if (c.usuario_id != null) ps.setLong(1, c.usuario_id); else ps.setNull(1, Types.BIGINT);
            ps.setString(2, c.sesion_anonima_hash);
            ps.setString(3, c.estado);
            ps.setLong(4, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public boolean eliminar(long id) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM mesacero.carritos WHERE id = ?")) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        }
    }
}
