package mx.edu.mesacero.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import mx.edu.mesacero.config.DatabasePool;
import mx.edu.mesacero.model.Zona;

public class ZonaDAO implements CrudDAO<Zona> {
    private Zona map(ResultSet rs) throws SQLException {
        Zona z = new Zona();
        z.id = rs.getInt("id");
        z.nombre = rs.getString("nombre");
        z.descripcion = rs.getString("descripcion");
        z.activa = rs.getBoolean("activa");
        var ts = rs.getTimestamp("actualizado_en");
        z.actualizado_en = ts != null ? ts.toInstant().toString() : null;
        return z;
    }

    @Override
    public List<Zona> listar(int limit, int offset) throws SQLException {
        var list = new ArrayList<Zona>();
        String sql = "SELECT id,nombre,descripcion,activa,actualizado_en FROM mesacero.zonas ORDER BY id LIMIT ? OFFSET ?";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, limit);
            ps.setInt(2, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(map(rs));
            }
        }
        return list;
    }

    @Override
    public Zona buscarPorId(long id) throws SQLException {
        String sql = "SELECT id,nombre,descripcion,activa,actualizado_en FROM mesacero.zonas WHERE id = ?";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public Zona crear(Zona z) throws SQLException {
        String sql = "INSERT INTO mesacero.zonas(nombre,descripcion,activa) VALUES (?,?,COALESCE(?,true)) RETURNING *";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, z.nombre);
            ps.setString(2, z.descripcion);
            if (z.activa != null) ps.setBoolean(3, z.activa); else ps.setNull(3, Types.BOOLEAN);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return map(rs);
            }
        }
    }

    @Override
    public Zona actualizar(long id, Zona z) throws SQLException {
        String sql = "UPDATE mesacero.zonas SET nombre=COALESCE(?,nombre), descripcion=COALESCE(?,descripcion), activa=COALESCE(?,activa) WHERE id=? RETURNING *";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, z.nombre);
            ps.setString(2, z.descripcion);
            if (z.activa != null) ps.setBoolean(3, z.activa); else ps.setNull(3, Types.BOOLEAN);
            ps.setLong(4, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public boolean eliminar(long id) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM mesacero.zonas WHERE id = ?")) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        }
    }
}
