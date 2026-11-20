package mx.edu.mesacero.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import mx.edu.mesacero.config.DatabasePool;
import mx.edu.mesacero.model.Mesa;

public class MesaDAO implements CrudDAO<Mesa> {
    private Mesa map(ResultSet rs) throws SQLException {
        Mesa m = new Mesa();
        m.id = rs.getLong("id");
        m.zona_id = rs.getInt("zona_id");
        m.numero = rs.getInt("numero");
        m.capacidad = rs.getInt("capacidad");
        m.estado_manual = rs.getString("estado_manual");
        var ts = rs.getTimestamp("actualizado_en");
        m.actualizado_en = ts != null ? ts.toInstant().toString() : null;
        return m;
    }

    @Override
    public List<Mesa> listar(int limit, int offset) throws SQLException {
        var list = new ArrayList<Mesa>();
        String sql = "SELECT id,zona_id,numero,capacidad,estado_manual,actualizado_en FROM mesacero.mesas ORDER BY id LIMIT ? OFFSET ?";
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
    public Mesa buscarPorId(long id) throws SQLException {
        String sql = "SELECT id,zona_id,numero,capacidad,estado_manual,actualizado_en FROM mesacero.mesas WHERE id = ?";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public Mesa crear(Mesa m) throws SQLException {
        String sql = "INSERT INTO mesacero.mesas(zona_id,numero,capacidad,estado_manual) VALUES (?,?,?,COALESCE(?,'activa')) RETURNING *";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            if (m.zona_id != null) ps.setInt(1, m.zona_id); else ps.setNull(1, Types.INTEGER);
            if (m.numero != null) ps.setInt(2, m.numero); else ps.setNull(2, Types.INTEGER);
            if (m.capacidad != null) ps.setInt(3, m.capacidad); else ps.setNull(3, Types.SMALLINT);
            ps.setString(4, m.estado_manual);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return map(rs);
            }
        }
    }

    @Override
    public Mesa actualizar(long id, Mesa m) throws SQLException {
        String sql = "UPDATE mesacero.mesas SET zona_id=COALESCE(?,zona_id), numero=COALESCE(?,numero), "
                + "capacidad=COALESCE(?,capacidad), estado_manual=COALESCE(?,estado_manual) WHERE id=? RETURNING *";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            if (m.zona_id != null) ps.setInt(1, m.zona_id); else ps.setNull(1, Types.INTEGER);
            if (m.numero != null) ps.setInt(2, m.numero); else ps.setNull(2, Types.INTEGER);
            if (m.capacidad != null) ps.setInt(3, m.capacidad); else ps.setNull(3, Types.SMALLINT);
            ps.setString(4, m.estado_manual);
            ps.setLong(5, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public boolean eliminar(long id) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM mesacero.mesas WHERE id = ?")) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        }
    }
}
