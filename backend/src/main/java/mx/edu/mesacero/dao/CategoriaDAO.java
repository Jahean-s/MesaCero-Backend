package mx.edu.mesacero.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import mx.edu.mesacero.config.DatabasePool;
import mx.edu.mesacero.model.Categoria;

public class CategoriaDAO implements CrudDAO<Categoria> {
    private Categoria map(ResultSet rs) throws SQLException {
        Categoria c = new Categoria();
        c.id = rs.getInt("id");
        c.nombre = rs.getString("nombre");
        c.orden = rs.getInt("orden");
        c.activa = rs.getBoolean("activa");
        var ts = rs.getTimestamp("actualizado_en");
        c.actualizado_en = ts != null ? ts.toInstant().toString() : null;
        return c;
    }

    @Override
    public List<Categoria> listar(int limit, int offset) throws SQLException {
        var list = new ArrayList<Categoria>();
        String sql = "SELECT id,nombre,orden,activa,actualizado_en FROM mesacero.categorias ORDER BY id LIMIT ? OFFSET ?";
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
    public Categoria buscarPorId(long id) throws SQLException {
        String sql = "SELECT id,nombre,orden,activa,actualizado_en FROM mesacero.categorias WHERE id = ?";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public Categoria crear(Categoria c) throws SQLException {
        String sql = "INSERT INTO mesacero.categorias(nombre,orden,activa) VALUES (?,COALESCE(?,0),COALESCE(?,true)) RETURNING *";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, c.nombre);
            if (c.orden != null) ps.setInt(2, c.orden); else ps.setNull(2, Types.SMALLINT);
            if (c.activa != null) ps.setBoolean(3, c.activa); else ps.setNull(3, Types.BOOLEAN);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return map(rs);
            }
        }
    }

    @Override
    public Categoria actualizar(long id, Categoria c) throws SQLException {
        String sql = "UPDATE mesacero.categorias SET nombre=COALESCE(?,nombre), orden=COALESCE(?,orden), activa=COALESCE(?,activa) WHERE id=? RETURNING *";
        try (Connection conn = DatabasePool.conexion(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, c.nombre);
            if (c.orden != null) ps.setInt(2, c.orden); else ps.setNull(2, Types.SMALLINT);
            if (c.activa != null) ps.setBoolean(3, c.activa); else ps.setNull(3, Types.BOOLEAN);
            ps.setLong(4, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public boolean eliminar(long id) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM mesacero.categorias WHERE id = ?")) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        }
    }
}
