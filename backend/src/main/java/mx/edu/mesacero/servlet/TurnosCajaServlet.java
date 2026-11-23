package mx.edu.mesacero.servlet;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.Map;
import mx.edu.mesacero.dao.TurnoCajaDAO;
import mx.edu.mesacero.http.Api;
import mx.edu.mesacero.model.TurnoCaja;
import mx.edu.mesacero.security.Permisos;

/**
 * Turnos de caja. Un cajero solo ve y modifica los suyos: cajero_id sale del token, abre con
 * apertura_efectivo y cierra con estado=cerrado + cierre_declarado (cerrado_en lo pone el servidor).
 *   GET /turnos-caja/actual        mi turno abierto (404 si no hay)
 *   GET /turnos-caja/{id}/corte    fila de vw_cortes_caja del turno (efectivo esperado y diferencia)
 */
@WebServlet("/api/admin/turnos-caja/*")
public final class TurnosCajaServlet extends BaseServlet {
    private final TurnoCajaDAO dao = new TurnoCajaDAO();

    private static boolean esCajero(HttpServletRequest req) { return Permisos.CAJERO.equals(req.getAttribute("auth.rol")); }
    private static long yo(HttpServletRequest req) {
        Object id = req.getAttribute("auth.userId");
        return id instanceof Long l ? l : -1L;
    }
    private boolean ajeno(HttpServletRequest req, TurnoCaja t) { return esCajero(req) && (t.cajero_id == null || t.cajero_id != yo(req)); }

    @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            String path = req.getPathInfo() == null ? "" : req.getPathInfo();
            if (path.equals("/actual")) {
                Long id = dao.turnoAbiertoDe(yo(req));
                TurnoCaja t = id == null ? null : dao.buscarPorId(id);
                if (t == null) Api.error(res, 404, "No hay un turno de caja abierto");
                else Api.send(res, 200, t);
                return;
            }
            if (path.matches("/[0-9]+/corte")) {
                long id = Api.positiveId(path.substring(1, path.indexOf("/corte")));
                TurnoCaja t = dao.buscarPorId(id);
                Map<String, Object> corte = (t == null || ajeno(req, t)) ? null : dao.corte(id);
                if (corte == null) Api.error(res, 404, "Turno de caja no encontrado");
                else Api.send(res, 200, corte);
                return;
            }
            Long id = optionalId(req);
            if (id != null) {
                TurnoCaja t = dao.buscarPorId(id);
                if (t == null || ajeno(req, t)) Api.error(res, 404, "Turno de caja no encontrado");
                else Api.send(res, 200, t);
            } else {
                int limit = Api.pageParam(req.getParameter("limit"), 50, 100);
                int offset = Api.pageParam(req.getParameter("offset"), 0, 1_000_000);
                var datos = esCajero(req) ? dao.listarDeCajero(yo(req), limit, offset) : dao.listar(limit, offset);
                Api.send(res, 200, Map.of("datos", datos, "limit", limit, "offset", offset));
            }
        } catch (Exception ex) { handleError(res, ex); }
    }

    @Override protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            if (optionalId(req) != null) throw new Api.BadRequest(405, "POST se envía a la colección, sin ID");
            TurnoCaja t = readModel(req, TurnoCaja.class);
            Api.dinero(t.apertura_efectivo, "apertura_efectivo");
            Api.dinero(t.cierre_declarado, "cierre_declarado");
            if (esCajero(req)) {
                if (t.cajero_id != null && t.cajero_id != yo(req)) throw new Api.BadRequest(400, "cajero_id no se envía: se toma de tu sesión");
                t.cajero_id = yo(req);
                t.estado = null; t.cierre_declarado = null; t.cerrado_en = null; // un turno nuevo siempre nace abierto
            } else if (t.cajero_id == null) {
                throw new Api.BadRequest(400, "Requiere cajero_id");
            }
            TurnoCaja creado = dao.crear(t);
            res.setHeader("Location", req.getRequestURI() + "/" + creado.id);
            Api.send(res, 201, creado);
        } catch (Exception ex) { handleError(res, ex); }
    }

    @Override protected void doPut(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            long id = requiredId(req);
            TurnoCaja cambios = readModel(req, TurnoCaja.class);
            Api.dinero(cambios.apertura_efectivo, "apertura_efectivo");
            Api.dinero(cambios.cierre_declarado, "cierre_declarado");
            if (esCajero(req)) {
                TurnoCaja actual = dao.buscarPorId(id);
                if (actual == null || ajeno(req, actual)) { Api.error(res, 404, "Turno de caja no encontrado"); return; }
                if (cambios.cajero_id != null || cambios.apertura_efectivo != null || cambios.cerrado_en != null
                        || (cambios.estado != null && !"cerrado".equals(cambios.estado))) {
                    throw new Api.BadRequest(400, "Un cajero solo puede cerrar su turno (estado=cerrado y cierre_declarado)");
                }
            }
            if ("cerrado".equals(cambios.estado)) {
                if (cambios.cierre_declarado == null) throw new Api.BadRequest(400, "Para cerrar el turno indica cierre_declarado");
                if (cambios.cerrado_en == null) cambios.cerrado_en = OffsetDateTime.now().toString();
            }
            TurnoCaja actualizado = dao.actualizar(id, cambios);
            if (actualizado == null) Api.error(res, 404, "Turno de caja no encontrado");
            else Api.send(res, 200, actualizado);
        } catch (Exception ex) { handleError(res, ex); }
    }

    @Override protected void doPatch(HttpServletRequest req, HttpServletResponse res) throws IOException {
        doPut(req, res);
    }

    @Override protected void doDelete(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            long id = requiredId(req);
            if (dao.eliminar(id)) res.setStatus(204);
            else Api.error(res, 404, "Turno de caja no encontrado");
        } catch (Exception ex) { handleError(res, ex); }
    }
}
