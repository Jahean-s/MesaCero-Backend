package mx.edu.mesacero.servlet;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import mx.edu.mesacero.dao.PedidoDAO;
import mx.edu.mesacero.http.Api;
import mx.edu.mesacero.model.Pedido;

@WebServlet("/api/admin/pedidos/*")
public final class PedidosServlet extends BaseServlet {
    private final PedidoDAO dao = new PedidoDAO();

    @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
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

    @Override protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            if (optionalId(req) != null) throw new Api.BadRequest(405, "POST se envía a la colección, sin ID");
            Pedido p = readModel(req, Pedido.class);
            if (p.mesa_id == null) throw new Api.BadRequest(400, "Requiere mesa_id");
            Pedido creado = dao.crear(p);
            res.setHeader("Location", req.getRequestURI() + "/" + creado.id);
            Api.send(res, 201, creado);
        } catch (Exception ex) { handleError(res, ex); }
    }

    @Override protected void doPut(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            long id = requiredId(req);
            Pedido datos=readModel(req, Pedido.class);
            if("mesero".equals(req.getAttribute("auth.rol"))){
                if(datos.mesa_id!=null||datos.usuario_id!=null||datos.mesero_id!=null||datos.reserva_id!=null||datos.notas!=null)throw new Api.BadRequest(403,"El mesero solo puede avanzar el estado");
                if(datos.estado==null||!java.util.Set.of("en_preparacion","listo","entregado","completado").contains(datos.estado))throw new Api.BadRequest(400,"Estado no permitido");
                String anterior=switch(datos.estado){case "en_preparacion"->"pendiente";case "listo"->"en_preparacion";case "entregado"->"listo";default->"entregado";};
                try(var c=mx.edu.mesacero.config.DatabasePool.conexion();var q=c.prepareStatement("UPDATE mesacero.pedidos SET estado=? WHERE id=? AND estado=? AND (?<>'completado' OR total<=COALESCE((SELECT sum(monto) FROM mesacero.pagos WHERE pedido_id=? AND estado='confirmado'),0)) RETURNING *")){
                    q.setString(1,datos.estado);q.setLong(2,id);q.setString(3,anterior);q.setString(4,datos.estado);q.setLong(5,id);
                    try(var rs=q.executeQuery()){if(!rs.next())throw new Api.BadRequest(409,"Transición no permitida o saldo pendiente");Api.send(res,200,Api.row(rs));}
                }return;
            }
            Pedido actualizado = dao.actualizar(id, datos);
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
