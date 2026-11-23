package mx.edu.mesacero.servlet;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import mx.edu.mesacero.dao.ProductoDAO;
import mx.edu.mesacero.http.Api;
import mx.edu.mesacero.model.Producto;

@WebServlet("/api/admin/productos/*")
public final class ProductosServlet extends BaseServlet {
    private final ProductoDAO dao = new ProductoDAO();

    @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            Long id = optionalId(req);
            if (id != null) {
                Producto p = dao.buscarPorId(id);
                if (p == null) Api.error(res, 404, "Producto no encontrado");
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
            Producto p = readModel(req, Producto.class);
            if (p.categoria_id == null || p.nombre == null || p.nombre.isBlank() || p.precio == null) {
                throw new Api.BadRequest(400, "Requiere categoria_id, nombre y precio");
            }
            Api.dinero(p.precio, "precio");
            Producto creado = dao.crear(p);
            res.setHeader("Location", req.getRequestURI() + "/" + creado.id);
            Api.send(res, 201, creado);
        } catch (Exception ex) { handleError(res, ex); }
    }

    @Override protected void doPut(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            long id = requiredId(req);
            Producto cambios = readModel(req, Producto.class);
            Api.dinero(cambios.precio, "precio");
            Producto actualizado = dao.actualizar(id, cambios);
            if (actualizado == null) Api.error(res, 404, "Producto no encontrado");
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
            else Api.error(res, 404, "Producto no encontrado");
        } catch (Exception ex) { handleError(res, ex); }
    }
}
