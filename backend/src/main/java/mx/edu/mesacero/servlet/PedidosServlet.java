package mx.edu.mesacero.servlet;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import mx.edu.mesacero.dao.PedidoDAO;
import mx.edu.mesacero.http.Api;
import mx.edu.mesacero.model.Pedido;
import mx.edu.mesacero.security.Permisos;

@WebServlet("/api/admin/pedidos/*")
public final class PedidosServlet extends BaseServlet {
    private final PedidoDAO dao = new PedidoDAO();

    @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            if ("/cuentas".equals(req.getPathInfo())) { cuentas(req, res); return; }
            Long id = optionalId(req);
            if (id != null) {
                Pedido p = dao.buscarPorId(id);
                if (p == null) Api.error(res, 404, "Pedido no encontrado");
                else Api.send(res, 200, p);
            } else {
                int limit = Api.pageParam(req.getParameter("limit"), 50, 100);
                int offset = Api.pageParam(req.getParameter("offset"), 0, 1_000_000);
                Api.send(res, 200, Map.of("datos", dao.listar(limit, offset), "limit", limit, "offset", offset));
            }
        } catch (Exception ex) { handleError(res, ex); }
    }

    /**
     * GET /api/admin/pedidos/cuentas?estado=&mesa_id=&solo_saldo=true : pedidos con total, pagado y saldo tal como
     * los calcula vw_cuenta_pedidos (y con sus renglones). Lo usa la caja para cobrar. Es un GET sobre "pedidos",
     * así que la matriz de permisos ya lo cubre (mesero, cajero y administrador).
     */
    private void cuentas(HttpServletRequest req, HttpServletResponse res) throws Exception {
        int limit = Api.pageParam(req.getParameter("limit"), 50, 100);
        int offset = Api.pageParam(req.getParameter("offset"), 0, 1_000_000);
        String estado = req.getParameter("estado");
        if (estado != null && !mx.edu.mesacero.dao.ComandaDAO.ESTADOS.contains(estado)) throw new Api.BadRequest(400, "Estado inválido");
        String mesa = req.getParameter("mesa_id");
        Long mesaId = mesa == null ? null : Api.positiveId(mesa);
        var datos = new mx.edu.mesacero.dao.ComandaDAO().listar(null, estado, mesaId, limit, offset);
        if ("true".equals(req.getParameter("solo_saldo"))) {
            datos.removeIf(f -> !(f.get("saldo") instanceof java.math.BigDecimal b && b.signum() > 0)
                    || "cancelado".equals(f.get("estado")));
        }
        Api.send(res, 200, Map.of("datos", datos, "limit", limit, "offset", offset));
    }

    @Override protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            if (optionalId(req) != null) throw new Api.BadRequest(405, "POST se envía a la colección, sin ID");
            Pedido p = readModel(req, Pedido.class);
            if (p.mesa_id == null) throw new Api.BadRequest(400, "Requiere mesa_id");
            if (Permisos.MESERO.equals(req.getAttribute("auth.rol"))) {
                if (p.mesero_id != null) throw new Api.BadRequest(400, "mesero_id no se envía: se toma de tu sesión");
                p.mesero_id = (Long) req.getAttribute("auth.userId");
            }
            Pedido creado = dao.crear(p);
            res.setHeader("Location", req.getRequestURI() + "/" + creado.id);
            Api.send(res, 201, creado);
        } catch (Exception ex) { handleError(res, ex); }
    }

    @Override protected void doPut(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            long id = requiredId(req);
            Pedido cambios = readModel(req, Pedido.class);
            if (!Permisos.ADMIN.equals(req.getAttribute("auth.rol"))
                    && (cambios.mesa_id != null || cambios.usuario_id != null || cambios.mesero_id != null || cambios.reserva_id != null)) {
                throw new Api.BadRequest(400, "Tu rol solo puede cambiar estado y notas del pedido");
            }
            Pedido actualizado = dao.actualizar(id, cambios);
            if (actualizado == null) Api.error(res, 404, "Pedido no encontrado");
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
            else Api.error(res, 404, "Pedido no encontrado");
        } catch (Exception ex) { handleError(res, ex); }
    }
}
