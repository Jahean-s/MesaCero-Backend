package mx.edu.mesacero.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import mx.edu.mesacero.config.DatabasePool;
import mx.edu.mesacero.model.Pedido;

public class PedidoDAO implements CrudDAO<Pedido> {
    private Pedido map(ResultSet rs) throws SQLException {
        Pedido p = new Pedido();
        p.id = rs.getLong("id");
        long mid = rs.getLong("mesa_id");
        p.mesa_id = rs.wasNull() ? null : mid;
        long uid = rs.getLong("usuario_id");
        p.usuario_id = rs.wasNull() ? null : uid;
        long msid = rs.getLong("mesero_id");
        p.mesero_id = rs.wasNull() ? null : msid;
        long rid = rs.getLong("reserva_id");
        p.reserva_id = rs.wasNull() ? null : rid;
        p.estado = rs.getString("estado");
        p.subtotal = rs.getBigDecimal("subtotal");
        p.total = rs.getBigDecimal("total");
        p.notas = rs.getString("notas");
        var c = rs.getTimestamp("creado_en");
        p.creado_en = c != null ? c.toInstant().toString() : null;
        var a = rs.getTimestamp("actualizado_en");
        p.actualizado_en = a != null ? a.toInstant().toString() : null;
        return p;
    }

    @Override
    public List<Pedido> listar(int limit, int offset) throws SQLException {
        var list = new ArrayList<Pedido>();
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM mesacero.pedidos ORDER BY id LIMIT ? OFFSET ?")) {
            ps.setInt(1, limit);
            ps.setInt(2, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(map(rs));
            }
        }
        return list;
    }

    @Override
    public Pedido buscarPorId(long id) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM mesacero.pedidos WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public Pedido crear(Pedido p) throws SQLException {
        String sql = "INSERT INTO mesacero.pedidos(mesa_id,usuario_id,mesero_id,reserva_id,estado,notas) "
                + "VALUES (?,?,?,?,COALESCE(?,'pendiente'),?) RETURNING *";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            if (p.mesa_id != null) ps.setLong(1, p.mesa_id); else ps.setNull(1, Types.BIGINT);
            if (p.usuario_id != null) ps.setLong(2, p.usuario_id); else ps.setNull(2, Types.BIGINT);
            if (p.mesero_id != null) ps.setLong(3, p.mesero_id); else ps.setNull(3, Types.BIGINT);
            if (p.reserva_id != null) ps.setLong(4, p.reserva_id); else ps.setNull(4, Types.BIGINT);
            ps.setString(5, p.estado);
            ps.setString(6, p.notas);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return map(rs);
            }
        }
    }

    @Override
    public Pedido actualizar(long id, Pedido p) throws SQLException {
        String sql = "UPDATE mesacero.pedidos SET mesa_id=COALESCE(?,mesa_id), usuario_id=COALESCE(?,usuario_id), "
                + "mesero_id=COALESCE(?,mesero_id), reserva_id=COALESCE(?,reserva_id), estado=COALESCE(?,estado), "
                + "notas=COALESCE(?,notas) WHERE id=? RETURNING *";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            if (p.mesa_id != null) ps.setLong(1, p.mesa_id); else ps.setNull(1, Types.BIGINT);
            if (p.usuario_id != null) ps.setLong(2, p.usuario_id); else ps.setNull(2, Types.BIGINT);
            if (p.mesero_id != null) ps.setLong(3, p.mesero_id); else ps.setNull(3, Types.BIGINT);
            if (p.reserva_id != null) ps.setLong(4, p.reserva_id); else ps.setNull(4, Types.BIGINT);
            ps.setString(5, p.estado);
            ps.setString(6, p.notas);
            ps.setLong(7, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public boolean eliminar(long id) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM mesacero.pedidos WHERE id = ?")) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        }
    }
}
