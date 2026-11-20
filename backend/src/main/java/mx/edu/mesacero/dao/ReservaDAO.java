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
import mx.edu.mesacero.model.Reserva;

public class ReservaDAO implements CrudDAO<Reserva> {
    private Reserva map(ResultSet rs) throws SQLException {
        Reserva r = new Reserva();
        r.id = rs.getLong("id");
        long uid = rs.getLong("usuario_id");
        r.usuario_id = rs.wasNull() ? null : uid;
        r.mesa_id = rs.getLong("mesa_id");
        r.nombre_contacto = rs.getString("nombre_contacto");
        r.telefono_contacto = rs.getString("telefono_contacto");
        r.personas = rs.getInt("personas");
        var ini = rs.getTimestamp("inicio");
        r.inicio = ini != null ? ini.toInstant().toString() : null;
        var fin = rs.getTimestamp("fin");
        r.fin = fin != null ? fin.toInstant().toString() : null;
        r.estado = rs.getString("estado");
        r.notas = rs.getString("notas");
        var c = rs.getTimestamp("creado_en");
        r.creado_en = c != null ? c.toInstant().toString() : null;
        var a = rs.getTimestamp("actualizado_en");
        r.actualizado_en = a != null ? a.toInstant().toString() : null;
        return r;
    }

    @Override
    public List<Reserva> listar(int limit, int offset) throws SQLException {
        var list = new ArrayList<Reserva>();
        String sql = "SELECT * FROM mesacero.reservas ORDER BY id LIMIT ? OFFSET ?";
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
    public Reserva buscarPorId(long id) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM mesacero.reservas WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public Reserva crear(Reserva r) throws SQLException {
        String sql = "INSERT INTO mesacero.reservas(usuario_id,mesa_id,nombre_contacto,telefono_contacto,personas,inicio,fin,estado,notas) "
                + "VALUES (?,?,?,?,?,?,?,COALESCE(?,'pendiente'),?) RETURNING *";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            if (r.usuario_id != null) ps.setLong(1, r.usuario_id); else ps.setNull(1, Types.BIGINT);
            if (r.mesa_id != null) ps.setLong(2, r.mesa_id); else ps.setNull(2, Types.BIGINT);
            ps.setString(3, r.nombre_contacto);
            ps.setString(4, r.telefono_contacto);
            if (r.personas != null) ps.setInt(5, r.personas); else ps.setNull(5, Types.SMALLINT);
            if (r.inicio != null) ps.setObject(6, OffsetDateTime.parse(r.inicio)); else ps.setNull(6, Types.TIMESTAMP_WITH_TIMEZONE);
            if (r.fin != null) ps.setObject(7, OffsetDateTime.parse(r.fin)); else ps.setNull(7, Types.TIMESTAMP_WITH_TIMEZONE);
            ps.setString(8, r.estado);
            ps.setString(9, r.notas);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return map(rs);
            }
        }
    }

    @Override
    public Reserva actualizar(long id, Reserva r) throws SQLException {
        String sql = "UPDATE mesacero.reservas SET usuario_id=COALESCE(?,usuario_id), mesa_id=COALESCE(?,mesa_id), "
                + "nombre_contacto=COALESCE(?,nombre_contacto), telefono_contacto=COALESCE(?,telefono_contacto), "
                + "personas=COALESCE(?,personas), inicio=COALESCE(?,inicio), fin=COALESCE(?,fin), "
                + "estado=COALESCE(?,estado), notas=COALESCE(?,notas) WHERE id=? RETURNING *";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            if (r.usuario_id != null) ps.setLong(1, r.usuario_id); else ps.setNull(1, Types.BIGINT);
            if (r.mesa_id != null) ps.setLong(2, r.mesa_id); else ps.setNull(2, Types.BIGINT);
            ps.setString(3, r.nombre_contacto);
            ps.setString(4, r.telefono_contacto);
            if (r.personas != null) ps.setInt(5, r.personas); else ps.setNull(5, Types.SMALLINT);
            if (r.inicio != null) ps.setObject(6, OffsetDateTime.parse(r.inicio)); else ps.setNull(6, Types.TIMESTAMP_WITH_TIMEZONE);
            if (r.fin != null) ps.setObject(7, OffsetDateTime.parse(r.fin)); else ps.setNull(7, Types.TIMESTAMP_WITH_TIMEZONE);
            ps.setString(8, r.estado);
            ps.setString(9, r.notas);
            ps.setLong(10, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public boolean eliminar(long id) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM mesacero.reservas WHERE id = ?")) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        }
    }
}
