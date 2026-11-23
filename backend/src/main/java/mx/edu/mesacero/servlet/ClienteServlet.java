package mx.edu.mesacero.servlet;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Map;
import mx.edu.mesacero.config.DatabasePool;
import mx.edu.mesacero.dao.ComandaDAO;
import mx.edu.mesacero.http.Api;
import mx.edu.mesacero.http.SqlErrors;

/**
 * Recursos del usuario autenticado (ClienteFilter ya validó el token contra la BD). El dueño SIEMPRE sale
 * del token; nunca se lee usuario_id del cuerpo ni de la URL.
 *  GET  /api/cliente/pedidos        mis pedidos (con renglones)
 *  GET  /api/cliente/pedidos/{id}   un pedido mío (404 si es de otra persona)
 *  POST /api/cliente/pedidos        crear mi pedido; precios y totales los calcula la BD
 *  GET  /api/cliente/reservas       mis reservas
 */
@WebServlet("/api/cliente/*")
public final class ClienteServlet extends HttpServlet {
    private final ComandaDAO comandas = new ComandaDAO();

    private static long yo(HttpServletRequest req) { return (Long) req.getAttribute("auth.userId"); }

    @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        String path = req.getPathInfo() == null ? "" : req.getPathInfo();
        try {
            if (path.equals("/pedidos")) {
                int limit = Api.pageParam(req.getParameter("limit"), 50, 100);
                int offset = Api.pageParam(req.getParameter("offset"), 0, 1_000_000);
                Api.send(res, 200, Map.of("datos", comandas.listar(yo(req), null, null, limit, offset),
                        "limit", limit, "offset", offset));
            } else if (path.matches("/pedidos/[0-9]+")) {
                Map<String, Object> p = comandas.buscar(Api.positiveId(path.substring("/pedidos/".length())), yo(req));
                if (p == null) Api.error(res, 404, "Pedido no encontrado");
                else Api.send(res, 200, p);
            } else if (path.equals("/reservas")) {
                int limit = Api.pageParam(req.getParameter("limit"), 50, 100);
                int offset = Api.pageParam(req.getParameter("offset"), 0, 1_000_000);
                var filas = new ArrayList<Map<String, Object>>();
                try (Connection conn = DatabasePool.conexion();
                     PreparedStatement ps = conn.prepareStatement(
                             "SELECT id,mesa_id,nombre_contacto,telefono_contacto,personas,inicio,fin,estado,notas,creado_en "
                             + "FROM mesacero.reservas WHERE usuario_id = ? ORDER BY inicio DESC LIMIT ? OFFSET ?")) {
                    ps.setLong(1, yo(req));
                    ps.setInt(2, limit);
                    ps.setInt(3, offset);
                    try (ResultSet rs = ps.executeQuery()) { while (rs.next()) filas.add(Api.row(rs)); }
                }
                Api.send(res, 200, Map.of("datos", filas, "limit", limit, "offset", offset));
            } else {
                Api.error(res, 404, "Ruta no encontrada");
            }
        } catch (Api.BadRequest ex) { Api.error(res, ex.status, ex.getMessage()); }
        catch (SQLException ex) { SqlErrors.handle(res, ex); }
    }

    @Override protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        if (!"/pedidos".equals(req.getPathInfo())) { Api.error(res, 404, "Ruta no encontrada"); return; }
        try {
            var pedido = comandas.crear(ComandaDAO.leer(Api.body(req)), yo(req), null);
            res.setHeader("Location", req.getRequestURI() + "/" + pedido.get("pedido_id"));
            Api.send(res, 201, pedido);
        } catch (Api.BadRequest ex) { Api.error(res, ex.status, ex.getMessage()); }
        catch (SQLException ex) { SqlErrors.handle(res, ex); }
    }
}
