package mx.edu.mesacero.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import mx.edu.mesacero.config.DatabasePool;
import mx.edu.mesacero.model.Rol;

public class RolDAO implements CrudDAO<Rol> {
    private Rol map(ResultSet rs) throws SQLException {
        Rol r = new Rol();
        r.id = rs.getInt("id");
        r.nombre = rs.getString("nombre");
        return r;
    }

    @Override
    public List<Rol> listar(int limit, int offset) throws SQLException {
        var list = new ArrayList<Rol>();
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("SELECT id,nombre FROM mesacero.roles ORDER BY id LIMIT ? OFFSET ?")) {
            ps.setInt(1, limit);
            ps.setInt(2, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(map(rs));
            }
        }
        return list;
    }

    @Override
    public Rol buscarPorId(long id) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("SELECT id,nombre FROM mesacero.roles WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public Rol crear(Rol r) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("INSERT INTO mesacero.roles(nombre) VALUES (?) RETURNING *")) {
            ps.setString(1, r.nombre);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return map(rs);
            }
        }
    }

    @Override
    public Rol actualizar(long id, Rol r) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("UPDATE mesacero.roles SET nombre=COALESCE(?,nombre) WHERE id=? RETURNING *")) {
            ps.setString(1, r.nombre);
            ps.setLong(2, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    @Override
    public boolean eliminar(long id) throws SQLException {
        try (Connection conn = DatabasePool.conexion();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM mesacero.roles WHERE id = ?")) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        }
    }
}
