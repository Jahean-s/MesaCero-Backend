package mx.edu.mesacero.servlet;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import mx.edu.mesacero.dao.PedidoDetalleDAO;
import mx.edu.mesacero.http.Api;
import mx.edu.mesacero.model.PedidoDetalle;

@WebServlet("/api/admin/pedido-detalles/*")
public final class PedidoDetallesServlet extends BaseServlet {
    private final PedidoDetalleDAO dao = new PedidoDetalleDAO();

    @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            Long id = optionalId(req);
            if (id != null) {
                PedidoDetalle d = dao.buscarPorId(id);
                if (d == null) Api.error(res, 404, "Detalle de pedido no encontrado");
                else Api.send(res, 200, d);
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
            PedidoDetalle d = readModel(req, PedidoDetalle.class);
            if (d.pedido_id == null || d.producto_id == null || d.cantidad == null || d.cantidad <= 0) {
                throw new Api.BadRequest(400, "Requiere pedido_id, producto_id y cantidad > 0");
            }
            PedidoDetalle creado = dao.crear(d);
            res.setHeader("Location", req.getRequestURI() + "/" + creado.id);
            Api.send(res, 201, creado);
        } catch (Exception ex) { handleError(res, ex); }
    }

    @Override protected void doPut(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            long id = requiredId(req);
            PedidoDetalle actualizado = dao.actualizar(id, readModel(req, PedidoDetalle.class));
            if (actualizado == null) Api.error(res, 404, "Detalle de pedido no encontrado");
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
            else Api.error(res, 404, "Detalle de pedido no encontrado");
        } catch (Exception ex) { handleError(res, ex); }
    }
}
