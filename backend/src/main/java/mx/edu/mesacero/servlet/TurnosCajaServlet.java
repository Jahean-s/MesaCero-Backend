package mx.edu.mesacero.servlet;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import mx.edu.mesacero.dao.TurnoCajaDAO;
import mx.edu.mesacero.http.Api;
import mx.edu.mesacero.model.TurnoCaja;

@WebServlet("/api/admin/turnos-caja/*")
public final class TurnosCajaServlet extends BaseServlet {
    private final TurnoCajaDAO dao = new TurnoCajaDAO();

    @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            Long id = optionalId(req);
            if (id != null) {
                TurnoCaja t = dao.buscarPorId(id);
                if (t == null) Api.error(res, 404, "Turno de caja no encontrado");
                else Api.send(res, 200, t);
            } else {
                int limit = Api.pageParam(req.getParameter("limit"), 50, 100);
                int offset = Api.pageParam(req.getParameter("offset"), 0, 1_000_000);
                Api.send(res, 200, Map.of("datos", dao.listar(limit, offset), "limit", limit, "offset", offset));
            }
        } catch (Exception ex) { handleError(res, ex); }
    }

    @Override protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            if (optionalId(req) != null) throw new Api.BadRequest(405, "POST se envía a la colección, sin ID");
            TurnoCaja t = readModel(req, TurnoCaja.class);
            if (t.cajero_id == null) throw new Api.BadRequest(400, "Requiere cajero_id");
            TurnoCaja creado = dao.crear(t);
            res.setHeader("Location", req.getRequestURI() + "/" + creado.id);
            Api.send(res, 201, creado);
        } catch (Exception ex) { handleError(res, ex); }
    }

    @Override protected void doPut(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            long id = requiredId(req);
            TurnoCaja actualizado = dao.actualizar(id, readModel(req, TurnoCaja.class));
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
