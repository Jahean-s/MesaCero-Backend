package mx.edu.mesacero.servlet;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import mx.edu.mesacero.dao.MesaDAO;
import mx.edu.mesacero.http.Api;
import mx.edu.mesacero.model.Mesa;

@WebServlet("/api/admin/mesas/*")
public final class MesasServlet extends BaseServlet {
    private final MesaDAO dao = new MesaDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            Long id = optionalId(req);
            if (id != null) {
                Mesa m = dao.buscarPorId(id);
                if (m == null)
                    Api.error(res, 404, "Mesa no encontrada");
                else
                    Api.send(res, 200, m);
            } else {
                int limit = Api.pageParam(req.getParameter("limit"), 50, 100);
                int offset = Api.pageParam(req.getParameter("offset"), 0, 1_000_000);
                Api.send(res, 200, Map.of("datos", dao.listar(limit, offset), "limit", limit, "offset", offset));
            }
        } catch (Exception ex) {
            handleError(res, ex);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            if (optionalId(req) != null)
                throw new Api.BadRequest(405, "POST se envía a la colección, sin ID");
            Mesa m = readModel(req, Mesa.class);
            if (m.zona_id == null || m.numero == null || m.numero <= 0 || m.capacidad == null || m.capacidad <= 0) {
                throw new Api.BadRequest(400, "Requiere zona_id, numero y capacidad válidos");
            }
            Mesa creada = dao.crear(m);
            res.setHeader("Location", req.getRequestURI() + "/" + creada.id);
            Api.send(res, 201, creada);
        } catch (Exception ex) {
            handleError(res, ex);
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            long id = requiredId(req);
            Mesa actualizada = dao.actualizar(id, readModel(req, Mesa.class));
            if (actualizada == null)
                Api.error(res, 404, "Mesa no encontrada");
            else
                Api.send(res, 200, actualizada);
        } catch (Exception ex) {
            handleError(res, ex);
        }
    }

    @Override
    protected void doPatch(HttpServletRequest req, HttpServletResponse res) throws IOException {
        doPut(req, res);
    }

    @Override
    protected void doPush(HttpServletRequest req, HttpServletResponse res)
            throws IOException {
        Api.send(res, 200, Map.of(
                "estado", "ok",
                "metodo", "PUSH",
                "recurso", "mesas",
                "mensaje", "Metodo PUSH ejecutado correctamente"));
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            long id = requiredId(req);
            if (dao.eliminar(id))
                res.setStatus(204);
            else
                Api.error(res, 404, "Mesa no encontrada");
        } catch (Exception ex) {
            handleError(res, ex);
        }
    }
}
