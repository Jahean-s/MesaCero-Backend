package mx.edu.mesacero.servlet;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import mx.edu.mesacero.config.DatabasePool;
import mx.edu.mesacero.dao.TurnoCajaDAO;
import mx.edu.mesacero.http.Api;
import mx.edu.mesacero.http.SqlErrors;
import mx.edu.mesacero.security.Permisos;

/**
 * Cobros: solo consulta y alta; cancelar/reembolsar necesita flujo autorizado propio.
 * Las reglas de dinero las hace la BD (trigger fn_validar_pago): no se paga más que el total del pedido y el
 * efectivo exige un turno de caja abierto. Aquí se añade: quién cobró (registrado_por, del token) y que un
 * cajero solo use su propio turno (si no manda turnoCajaId, se usa su turno abierto).
 */
@WebServlet("/api/admin/pagos")
public final class PagosServlet extends HttpServlet {
    private static final Set<String> METODOS = Set.of("efectivo", "tarjeta", "transferencia");
    private final TurnoCajaDAO turnos = new TurnoCajaDAO();

    @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        var rows = new ArrayList<Map<String, Object>>();
        try {
            String ped = req.getParameter("pedido_id");
            Long pedidoId = ped == null ? null : Api.positiveId(ped);
            try (Connection conn = DatabasePool.conexion();
                 PreparedStatement stmt = conn.prepareStatement(
                         "SELECT id,pedido_id,turno_caja_id,registrado_por,metodo,estado,monto,creado_en FROM mesacero.pagos "
                         + "WHERE (?::bigint IS NULL OR pedido_id = ?) ORDER BY id DESC LIMIT 100")) {
                stmt.setObject(1, pedidoId, Types.BIGINT);
                stmt.setObject(2, pedidoId, Types.BIGINT);
                try (ResultSet rs = stmt.executeQuery()) { while (rs.next()) rows.add(Api.row(rs)); }
            }
            Api.send(res, 200, rows);
        } catch (Api.BadRequest ex) { Api.error(res, ex.status, ex.getMessage()); }
        catch (SQLException ex) { SqlErrors.handle(res, ex); }
    }

    @Override protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            JsonNode body = Api.body(req);
            JsonNode pedido = body.get("pedidoId"), monto = body.get("monto");
            JsonNode metodo = body.get("metodo"), turno = body.get("turnoCajaId");
            if (pedido == null || !pedido.canConvertToLong() || pedido.longValue() <= 0 ||
                    monto == null || !monto.isNumber() || monto.decimalValue().signum() <= 0 ||
                    metodo == null || !metodo.isTextual() || !METODOS.contains(metodo.asText()))
                throw new Api.BadRequest(400, "Requiere pedidoId, monto positivo y metodo (efectivo, tarjeta o transferencia)");
            BigDecimal importe = Api.dinero(monto.decimalValue(), "monto");
            boolean efectivo = "efectivo".equals(metodo.asText());
            boolean cajero = Permisos.CAJERO.equals(req.getAttribute("auth.rol"));
            Object uid = req.getAttribute("auth.userId");
            long usuarioId = uid instanceof Long l ? l : -1L;

            Long turnoId = null;
            if (turno != null && !turno.isNull()) {
                if (!turno.canConvertToLong() || turno.longValue() <= 0) throw new Api.BadRequest(400, "turnoCajaId inválido");
                turnoId = turno.longValue();
            }
            if (cajero) {
                if (turnoId == null && efectivo) {
                    turnoId = turnos.turnoAbiertoDe(usuarioId);
                    if (turnoId == null) throw new Api.BadRequest(409, "No tienes un turno de caja abierto: ábrelo antes de cobrar en efectivo");
                } else if (turnoId != null) {
                    var t = turnos.buscarPorId(turnoId);
                    if (t == null || t.cajero_id == null || t.cajero_id != usuarioId) {
                        throw new Api.BadRequest(403, "Ese turno de caja no es tuyo");
                    }
                }
            } else if (efectivo && turnoId == null) {
                throw new Api.BadRequest(400, "El cobro en efectivo requiere turnoCajaId");
            }

            try (Connection conn = DatabasePool.conexion();
                 PreparedStatement stmt = conn.prepareStatement(
                         "INSERT INTO mesacero.pagos(pedido_id,turno_caja_id,registrado_por,metodo,estado,monto) " +
                         "VALUES (?,?,?,?,'confirmado',?) RETURNING id,pedido_id,turno_caja_id,registrado_por,metodo,estado,monto,creado_en")) {
                stmt.setLong(1, pedido.longValue());
                stmt.setObject(2, turnoId, Types.BIGINT);
                stmt.setObject(3, usuarioId > 0 ? usuarioId : null, Types.BIGINT);
                stmt.setString(4, metodo.asText());
                stmt.setBigDecimal(5, importe);
                Map<String, Object> pago;
                try (ResultSet rs = stmt.executeQuery()) { rs.next(); pago = Api.row(rs); }
                // Saldo resultante tal como lo calcula la vista (no se recalcula aquí).
                try (PreparedStatement cuenta = conn.prepareStatement(
                        "SELECT total,pagado,saldo,estado_pago FROM mesacero.vw_cuenta_pedidos WHERE pedido_id = ?")) {
                    cuenta.setLong(1, pedido.longValue());
                    try (ResultSet rs = cuenta.executeQuery()) { if (rs.next()) pago.put("cuenta", Api.row(rs)); }
                }
                Api.send(res, 201, pago);
            }
        } catch (Api.BadRequest ex) { Api.error(res, ex.status, ex.getMessage()); }
        catch (SQLException ex) { SqlErrors.handle(res, ex); }
    }
}
