package mx.edu.mesacero.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import mx.edu.mesacero.config.DatabasePool;
import mx.edu.mesacero.model.PedidoDetalle;

public class PedidoDetalleDAO implements CrudDAO<PedidoDetalle> {
    private PedidoDetalle map(ResultSet rs) throws SQLException {
        PedidoDetalle d = new PedidoDetalle();
        d.id = rs.getLong("id");
        d.pedido_id = rs.getLong("pedido_id");
        d.producto_id = rs.getLong("producto_id");
        d.cantidad = rs.getInt("cantidad");
        d.precio_unitario = rs.getBigDecimal("precio_unitario");
        d.subtotal = rs.getBigDecimal("subtotal");
        d.observaciones = rs.getString("observaciones");
        return d;
    }

    @Override
    public List<PedidoDetalle> listar(int limit, int offset) throws SQLException {
        var list = new ArrayList<PedidoDetalle>();
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM mesacero.pedido_detalles ORDER BY id LIMIT ? OFFSET ?")) {
            ps.setInt(1, limit);
            ps.setInt(2, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(map(rs));
            }
        }
        return list;
    }

    @Override
    public PedidoDetalle buscarPorId(long id) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM mesacero.pedido_detalles WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public PedidoDetalle crear(PedidoDetalle d) throws SQLException {
        String sql = "INSERT INTO mesacero.pedido_detalles(pedido_id,producto_id,cantidad,observaciones) VALUES (?,?,?,?) RETURNING *";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            if (d.pedido_id != null) ps.setLong(1, d.pedido_id); else ps.setNull(1, Types.BIGINT);
            if (d.producto_id != null) ps.setLong(2, d.producto_id); else ps.setNull(2, Types.BIGINT);
            if (d.cantidad != null) ps.setInt(3, d.cantidad); else ps.setNull(3, Types.INTEGER);
            ps.setString(4, d.observaciones);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return map(rs);
            }
        }
    }

    @Override
    public PedidoDetalle actualizar(long id, PedidoDetalle d) throws SQLException {
        String sql = "UPDATE mesacero.pedido_detalles SET pedido_id=COALESCE(?,pedido_id), producto_id=COALESCE(?,producto_id), "
                + "cantidad=COALESCE(?,cantidad), observaciones=COALESCE(?,observaciones) WHERE id=? RETURNING *";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            if (d.pedido_id != null) ps.setLong(1, d.pedido_id); else ps.setNull(1, Types.BIGINT);
            if (d.producto_id != null) ps.setLong(2, d.producto_id); else ps.setNull(2, Types.BIGINT);
            if (d.cantidad != null) ps.setInt(3, d.cantidad); else ps.setNull(3, Types.INTEGER);
            ps.setString(4, d.observaciones);
            ps.setLong(5, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public boolean eliminar(long id) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM mesacero.pedido_detalles WHERE id = ?")) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        }
    }
}
