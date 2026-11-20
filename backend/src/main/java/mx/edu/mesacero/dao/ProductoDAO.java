package mx.edu.mesacero.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import mx.edu.mesacero.config.DatabasePool;
import mx.edu.mesacero.model.Producto;

public class ProductoDAO implements CrudDAO<Producto> {
    private Producto map(ResultSet rs) throws SQLException {
        Producto p = new Producto();
        p.id = rs.getLong("id");
        p.categoria_id = rs.getInt("categoria_id");
        p.nombre = rs.getString("nombre");
        p.descripcion = rs.getString("descripcion");
        p.precio = rs.getBigDecimal("precio");
        p.foto_url = rs.getString("foto_url");
        p.etiqueta = rs.getString("etiqueta");
        p.disponible = rs.getBoolean("disponible");
        p.activo = rs.getBoolean("activo");
        p.orden = rs.getInt("orden");
        var c = rs.getTimestamp("creado_en");
        p.creado_en = c != null ? c.toInstant().toString() : null;
        var a = rs.getTimestamp("actualizado_en");
        p.actualizado_en = a != null ? a.toInstant().toString() : null;
        return p;
    }

    @Override
    public List<Producto> listar(int limit, int offset) throws SQLException {
        var list = new ArrayList<Producto>();
        String sql = "SELECT id,categoria_id,nombre,descripcion,precio,foto_url,etiqueta,disponible,activo,orden,creado_en,actualizado_en "
                + "FROM mesacero.productos ORDER BY id LIMIT ? OFFSET ?";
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
    public Producto buscarPorId(long id) throws SQLException {
        String sql = "SELECT id,categoria_id,nombre,descripcion,precio,foto_url,etiqueta,disponible,activo,orden,creado_en,actualizado_en "
                + "FROM mesacero.productos WHERE id = ?";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public Producto crear(Producto p) throws SQLException {
        String sql = "INSERT INTO mesacero.productos(categoria_id,nombre,descripcion,precio,foto_url,etiqueta,disponible,activo,orden) "
                + "VALUES (?,?,COALESCE(?,''),?,COALESCE(?,''),?,COALESCE(?,true),COALESCE(?,true),COALESCE(?,0)) RETURNING *";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            if (p.categoria_id != null) ps.setInt(1, p.categoria_id); else ps.setNull(1, Types.INTEGER);
            ps.setString(2, p.nombre);
            ps.setString(3, p.descripcion);
            ps.setBigDecimal(4, p.precio);
            ps.setString(5, p.foto_url);
            ps.setString(6, p.etiqueta);
            if (p.disponible != null) ps.setBoolean(7, p.disponible); else ps.setNull(7, Types.BOOLEAN);
            if (p.activo != null) ps.setBoolean(8, p.activo); else ps.setNull(8, Types.BOOLEAN);
            if (p.orden != null) ps.setInt(9, p.orden); else ps.setNull(9, Types.INTEGER);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return map(rs);
            }
        }
    }

    @Override
    public Producto actualizar(long id, Producto p) throws SQLException {
        String sql = "UPDATE mesacero.productos SET categoria_id=COALESCE(?,categoria_id), nombre=COALESCE(?,nombre), "
                + "descripcion=COALESCE(?,descripcion), precio=COALESCE(?,precio), foto_url=COALESCE(?,foto_url), "
                + "etiqueta=COALESCE(?,etiqueta), disponible=COALESCE(?,disponible), activo=COALESCE(?,activo), "
                + "orden=COALESCE(?,orden) WHERE id=? RETURNING *";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            if (p.categoria_id != null) ps.setInt(1, p.categoria_id); else ps.setNull(1, Types.INTEGER);
            ps.setString(2, p.nombre);
            ps.setString(3, p.descripcion);
            ps.setBigDecimal(4, p.precio);
            ps.setString(5, p.foto_url);
            ps.setString(6, p.etiqueta);
            if (p.disponible != null) ps.setBoolean(7, p.disponible); else ps.setNull(7, Types.BOOLEAN);
            if (p.activo != null) ps.setBoolean(8, p.activo); else ps.setNull(8, Types.BOOLEAN);
            if (p.orden != null) ps.setInt(9, p.orden); else ps.setNull(9, Types.INTEGER);
            ps.setLong(10, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public boolean eliminar(long id) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM mesacero.productos WHERE id = ?")) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        }
    }
}
