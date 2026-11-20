package mx.edu.mesacero.servlet;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import mx.edu.mesacero.dao.ReservaDAO;
import mx.edu.mesacero.http.Api;
import mx.edu.mesacero.model.Reserva;

@WebServlet("/api/admin/reservas/*")
public final class ReservasServlet extends BaseServlet {
    private final ReservaDAO dao = new ReservaDAO();

    @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            Long id = optionalId(req);
            if (id != null) {
                Reserva r = dao.buscarPorId(id);
                if (r == null) Api.error(res, 404, "Reserva no encontrada");
                else Api.send(res, 200, r);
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
            Reserva r = readModel(req, Reserva.class);
            if (r.mesa_id == null || r.nombre_contacto == null || r.personas == null || r.inicio == null || r.fin == null) {
                throw new Api.BadRequest(400, "Requiere mesa_id, nombre_contacto, personas, inicio y fin");
            }
            Reserva creada = dao.crear(r);
            res.setHeader("Location", req.getRequestURI() + "/" + creada.id);
            Api.send(res, 201, creada);
        } catch (Exception ex) { handleError(res, ex); }
    }

    @Override protected void doPut(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            long id = requiredId(req);
            Reserva actualizada = dao.actualizar(id, readModel(req, Reserva.class));
            if (actualizada == null) Api.error(res, 404, "Reserva no encontrada");
            else Api.send(res, 200, actualizada);
        } catch (Exception ex) { handleError(res, ex); }
    }

    @Override protected void doPatch(HttpServletRequest req, HttpServletResponse res) throws IOException {
        doPut(req, res);
    }

    @Override protected void doDelete(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            long id = requiredId(req);
            if (dao.eliminar(id)) res.setStatus(204);
            else Api.error(res, 404, "Reserva no encontrada");
        } catch (Exception ex) { handleError(res, ex); }
    }
}
