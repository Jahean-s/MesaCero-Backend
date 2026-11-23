package mx.edu.mesacero.dao;

import com.fasterxml.jackson.databind.JsonNode;
import java.sql.Array;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import mx.edu.mesacero.config.DatabasePool;
import mx.edu.mesacero.http.Api;

/**
 * Pedido + renglones en una sola transacción. NO calcula precios ni totales: los pone la BD
 * (trigger fn_preparar_detalle / fn_recalcular_pedido) y aquí solo se leen de vw_cuenta_pedidos.
 */
public class ComandaDAO {
    public static final Set<String> ESTADOS = Set.of("pendiente", "en_preparacion", "listo", "entregado", "completado", "cancelado");

    public record Item(long productoId, int cantidad) {}
    public record Solicitud(long mesaId, String notas, List<Item> items) {}

    /** Valida el JSON {mesaId, notas?, items:[{productoId, cantidad}]}. Suma renglones repetidos del mismo producto. */
    public static Solicitud leer(JsonNode body) throws Api.BadRequest {
        JsonNode mesa = body.get("mesaId");
        JsonNode items = body.get("items");
        if (mesa == null || !mesa.canConvertToLong() || mesa.longValue() <= 0
                || items == null || !items.isArray() || items.isEmpty() || items.size() > 50)
            throw new Api.BadRequest(400, "Indica mesaId y de 1 a 50 items");
        Map<Long, Integer> acumulado = new LinkedHashMap<>();
        for (JsonNode item : items) {
            if (!item.isObject() || !item.path("productoId").canConvertToLong() || item.path("productoId").longValue() <= 0
                    || !item.path("cantidad").canConvertToInt()
                    || item.path("cantidad").intValue() < 1 || item.path("cantidad").intValue() > 99)
                throw new Api.BadRequest(400, "Cada item requiere productoId y cantidad entre 1 y 99");
            acumulado.merge(item.get("productoId").longValue(), item.get("cantidad").intValue(), Integer::sum);
        }
        List<Item> lista = new ArrayList<>();
        for (var e : acumulado.entrySet()) {
            if (e.getValue() > 99) throw new Api.BadRequest(400, "La cantidad total de un producto no puede pasar de 99");
            lista.add(new Item(e.getKey(), e.getValue()));
        }
        String notas = body.hasNonNull("notas") && body.get("notas").isTextual() ? body.get("notas").asText() : null;
        if (notas != null && notas.length() > 500) throw new Api.BadRequest(400, "Las notas admiten máximo 500 caracteres");
        return new Solicitud(mesa.longValue(), notas, lista);
    }

    public Map<String, Object> crear(Solicitud s, Long usuarioId, Long meseroId) throws SQLException {
        Map<String, Object> pedido;
        try (Connection conn = DatabasePool.conexion()) {
            conn.setAutoCommit(false);
            try {
                long id;
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO mesacero.pedidos(mesa_id,usuario_id,mesero_id,notas) VALUES (?,?,?,?) RETURNING id")) {
                    ps.setLong(1, s.mesaId());
                    ps.setObject(2, usuarioId, java.sql.Types.BIGINT);
                    ps.setObject(3, meseroId, java.sql.Types.BIGINT);
                    ps.setString(4, s.notas());
                    try (ResultSet rs = ps.executeQuery()) { rs.next(); id = rs.getLong(1); }
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO mesacero.pedido_detalles(pedido_id,producto_id,cantidad) VALUES (?,?,?)")) {
                    for (Item it : s.items()) {
                        ps.setLong(1, id);
                        ps.setLong(2, it.productoId());
                        ps.setInt(3, it.cantidad());
                        ps.executeUpdate();
                    }
                }
                pedido = unoConDetalles(conn, id, null);
                conn.commit();
            } catch (SQLException | RuntimeException ex) {
                conn.rollback();
                throw ex;
            }
        }
        return pedido;
    }

    /** @param usuarioId si no es null, solo devuelve el pedido si pertenece a ese usuario. */
    public Map<String, Object> buscar(long pedidoId, Long usuarioId) throws SQLException {
        try (Connection conn = DatabasePool.conexion()) {
            return unoConDetalles(conn, pedidoId, usuarioId);
        }
    }

    private Map<String, Object> unoConDetalles(Connection conn, long id, Long usuarioId) throws SQLException {
        Map<String, Object> fila = null;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT * FROM mesacero.vw_cuenta_pedidos WHERE pedido_id = ? AND (?::bigint IS NULL OR usuario_id = ?)")) {
            ps.setLong(1, id);
            ps.setObject(2, usuarioId, java.sql.Types.BIGINT);
            ps.setObject(3, usuarioId, java.sql.Types.BIGINT);
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) fila = Api.row(rs); }
        }
        if (fila == null) return null;
        fila.put("detalles", detalles(conn, List.of(id)).getOrDefault(id, List.of()));
        return fila;
    }

    /** Lista pedidos (más recientes primero) con sus renglones. Filtros opcionales. */
    public List<Map<String, Object>> listar(Long usuarioId, String estado, Long mesaId, int limit, int offset)
            throws SQLException {
        List<Map<String, Object>> filas = new ArrayList<>();
        try (Connection conn = DatabasePool.conexion()) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT * FROM mesacero.vw_cuenta_pedidos WHERE (?::bigint IS NULL OR usuario_id = ?) "
                    + "AND (?::text IS NULL OR estado = ?) AND (?::bigint IS NULL OR mesa_id = ?) "
                    + "ORDER BY pedido_id DESC LIMIT ? OFFSET ?")) {
                ps.setObject(1, usuarioId, java.sql.Types.BIGINT);
                ps.setObject(2, usuarioId, java.sql.Types.BIGINT);
                ps.setString(3, estado);
                ps.setString(4, estado);
                ps.setObject(5, mesaId, java.sql.Types.BIGINT);
                ps.setObject(6, mesaId, java.sql.Types.BIGINT);
                ps.setInt(7, limit);
                ps.setInt(8, offset);
                try (ResultSet rs = ps.executeQuery()) { while (rs.next()) filas.add(Api.row(rs)); }
            }
            List<Long> ids = new ArrayList<>();
            for (var f : filas) ids.add(((Number) f.get("pedido_id")).longValue());
            Map<Long, List<Map<String, Object>>> det = detalles(conn, ids);
            for (var f : filas) f.put("detalles", det.getOrDefault(((Number) f.get("pedido_id")).longValue(), List.of()));
        }
        return filas;
    }

    private Map<Long, List<Map<String, Object>>> detalles(Connection conn, List<Long> ids) throws SQLException {
        Map<Long, List<Map<String, Object>>> out = new LinkedHashMap<>();
        if (ids.isEmpty()) return out;
        Array arr = conn.createArrayOf("bigint", ids.toArray());
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT id,pedido_id,producto_id,producto_nombre,cantidad,precio_unitario,subtotal,observaciones "
                + "FROM mesacero.pedido_detalles WHERE pedido_id = ANY(?) ORDER BY pedido_id, id")) {
            ps.setArray(1, arr);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> d = Api.row(rs);
                    out.computeIfAbsent(((Number) d.get("pedido_id")).longValue(), k -> new ArrayList<>()).add(d);
                }
            }
        } finally { arr.free(); }
        return out;
    }
}
