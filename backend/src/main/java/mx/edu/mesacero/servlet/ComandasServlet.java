package mx.edu.mesacero.servlet;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import mx.edu.mesacero.dao.ComandaDAO;
import mx.edu.mesacero.http.Api;
import mx.edu.mesacero.security.Permisos;

/**
 * Comandas = pedido + renglones. POST es ATÓMICO y el precio lo elige el trigger de PostgreSQL.
 * GET lista las comandas reales (con sus renglones) para el personal.
 * Si quien crea es un mesero, mesero_id sale del token y se rechaza si viene en el cuerpo.
 */
@WebServlet("/api/admin/comandas/*")
public final class ComandasServlet extends BaseServlet {
    private final ComandaDAO dao = new ComandaDAO();

    @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            Long id = optionalId(req);
            if (id != null) {
                Map<String, Object> c = dao.buscar(id, null);
                if (c == null) Api.error(res, 404, "Comanda no encontrada");
                else Api.send(res, 200, c);
                return;
            }
            int limit = Api.pageParam(req.getParameter("limit"), 50, 100);
            int offset = Api.pageParam(req.getParameter("offset"), 0, 1_000_000);
            String estado = req.getParameter("estado");
            if (estado != null && !ComandaDAO.ESTADOS.contains(estado)) throw new Api.BadRequest(400, "Estado inválido");
            String mesa = req.getParameter("mesa_id");
            Long mesaId = mesa == null ? null : Api.positiveId(mesa);
            Api.send(res, 200, Map.of("datos", dao.listar(null, estado, mesaId, limit, offset), "limit", limit, "offset", offset));
        } catch (Exception ex) { handleError(res, ex); }
    }

    @Override protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            if (optionalId(req) != null) throw new Api.BadRequest(405, "POST se envía a la colección, sin ID");
            JsonNode body = Api.body(req);
            String rol = (String) req.getAttribute("auth.rol");
            Long meseroId = null;
            if (Permisos.MESERO.equals(rol)) {
                if (body.has("meseroId") || body.has("mesero_id"))
                    throw new Api.BadRequest(400, "meseroId no se envía: se toma de tu sesión");
                meseroId = (Long) req.getAttribute("auth.userId");
            }
            Map<String, Object> pedido = dao.crear(ComandaDAO.leer(body), null, meseroId);
            res.setHeader("Location", req.getRequestURI() + "/" + pedido.get("pedido_id"));
            Api.send(res, 201, pedido);
        } catch (Exception ex) { handleError(res, ex); }
    }
}
