package mx.edu.mesacero.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import mx.edu.mesacero.config.DatabasePool;
import mx.edu.mesacero.model.TurnoCaja;

public class TurnoCajaDAO implements CrudDAO<TurnoCaja> {
    private TurnoCaja map(ResultSet rs) throws SQLException {
        TurnoCaja t = new TurnoCaja();
        t.id = rs.getLong("id");
        t.cajero_id = rs.getLong("cajero_id");
        t.apertura_efectivo = rs.getBigDecimal("apertura_efectivo");
        t.cierre_declarado = rs.getBigDecimal("cierre_declarado");
        var ab = rs.getTimestamp("abierto_en");
        t.abierto_en = ab != null ? ab.toInstant().toString() : null;
        var ce = rs.getTimestamp("cerrado_en");
        t.cerrado_en = ce != null ? ce.toInstant().toString() : null;
        t.estado = rs.getString("estado");
        var a = rs.getTimestamp("actualizado_en");
        t.actualizado_en = a != null ? a.toInstant().toString() : null;
        return t;
    }

    @Override
    public List<TurnoCaja> listar(int limit, int offset) throws SQLException {
        var list = new ArrayList<TurnoCaja>();
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM mesacero.turnos_caja ORDER BY id LIMIT ? OFFSET ?")) {
            ps.setInt(1, limit);
            ps.setInt(2, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(map(rs));
            }
        }
        return list;
    }

    @Override
    public TurnoCaja buscarPorId(long id) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM mesacero.turnos_caja WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public TurnoCaja crear(TurnoCaja t) throws SQLException {
        String sql = "INSERT INTO mesacero.turnos_caja(cajero_id,apertura_efectivo,cierre_declarado,cerrado_en,estado) "
                + "VALUES (?,COALESCE(?,0),?,?,COALESCE(?,'abierto')) RETURNING *";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            if (t.cajero_id != null) ps.setLong(1, t.cajero_id); else ps.setNull(1, Types.BIGINT);
            ps.setBigDecimal(2, t.apertura_efectivo);
            ps.setBigDecimal(3, t.cierre_declarado);
            if (t.cerrado_en != null) ps.setObject(4, OffsetDateTime.parse(t.cerrado_en)); else ps.setNull(4, Types.TIMESTAMP_WITH_TIMEZONE);
            ps.setString(5, t.estado);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return map(rs);
            }
        }
    }

    @Override
    public TurnoCaja actualizar(long id, TurnoCaja t) throws SQLException {
        String sql = "UPDATE mesacero.turnos_caja SET cajero_id=COALESCE(?,cajero_id), apertura_efectivo=COALESCE(?,apertura_efectivo), "
                + "cierre_declarado=COALESCE(?,cierre_declarado), cerrado_en=COALESCE(?,cerrado_en), estado=COALESCE(?,estado) WHERE id=? RETURNING *";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            if (t.cajero_id != null) ps.setLong(1, t.cajero_id); else ps.setNull(1, Types.BIGINT);
            ps.setBigDecimal(2, t.apertura_efectivo);
            ps.setBigDecimal(3, t.cierre_declarado);
            if (t.cerrado_en != null) ps.setObject(4, OffsetDateTime.parse(t.cerrado_en)); else ps.setNull(4, Types.TIMESTAMP_WITH_TIMEZONE);
            ps.setString(5, t.estado);
            ps.setLong(6, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public boolean eliminar(long id) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM mesacero.turnos_caja WHERE id = ?")) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    public java.util.List<TurnoCaja> listarDeCajero(long cajeroId, int limit, int offset) throws SQLException {
        var list = new java.util.ArrayList<TurnoCaja>();
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM mesacero.turnos_caja WHERE cajero_id = ? ORDER BY id DESC LIMIT ? OFFSET ?")) {
            ps.setLong(1, cajeroId);
            ps.setInt(2, limit);
            ps.setInt(3, offset);
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) list.add(map(rs)); }
        }
        return list;
    }

    /** Id del turno abierto de ese cajero, o null. */
    public Long turnoAbiertoDe(long cajeroId) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("SELECT id FROM mesacero.turnos_caja WHERE cajero_id = ? AND estado = 'abierto'")) {
            ps.setLong(1, cajeroId);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? rs.getLong(1) : null; }
        }
    }

    /** Fila de vw_cortes_caja (efectivo esperado, diferencia, etc.) de un turno, o null. */
    public java.util.Map<String, Object> corte(long turnoId) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM mesacero.vw_cortes_caja WHERE turno_id = ?")) {
            ps.setLong(1, turnoId);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? mx.edu.mesacero.http.Api.row(rs) : null; }
        }
    }
}
