package mx.edu.mesacero.servlet;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import mx.edu.mesacero.http.Api;
import mx.edu.mesacero.http.SqlErrors;

/**
 * Clase base para los Servlets individuales: agrega soporte PATCH y utilidades
 * de ruta/JSON.
 */
public abstract class BaseServlet extends HttpServlet {
    @Override
    protected void service(HttpServletRequest req, HttpServletResponse res)
            throws ServletException, IOException {
        if ("PATCH".equalsIgnoreCase(req.getMethod())) {
            doPatch(req, res);
        } else if ("PUSH".equalsIgnoreCase(req.getMethod())) {
            doPush(req, res);
        } else {
            super.service(req, res);
        }
    }

    protected void doPatch(HttpServletRequest req, HttpServletResponse res) throws IOException {
        Api.error(res, HttpServletResponse.SC_METHOD_NOT_ALLOWED, "PATCH no soportado en este recurso");
    }

    protected void doPush(HttpServletRequest req, HttpServletResponse res)
        throws IOException {
    Api.error(res, HttpServletResponse.SC_METHOD_NOT_ALLOWED,
            "PUSH no soportado en este recurso");
}

    protected Long optionalId(HttpServletRequest req) throws Api.BadRequest {
        String path = req.getPathInfo();
        if (path == null || path.equals("/") || path.isEmpty())
            return null;
        if (!path.matches("/[0-9]+"))
            throw new Api.BadRequest(400, "Ruta de recurso inválida");
        return Api.positiveId(path.substring(1));
    }

    protected long requiredId(HttpServletRequest req) throws Api.BadRequest {
        Long id = optionalId(req);
        if (id == null)
            throw new Api.BadRequest(400, "Indica el ID en la ruta, por ejemplo /1");
        return id;
    }

    protected <T> T readModel(HttpServletRequest req, Class<T> clazz) throws IOException, Api.BadRequest {
        JsonNode body = Api.body(req);
        try {
            return Api.JSON.treeToValue(body, clazz);
        } catch (Exception ex) {
            throw new Api.BadRequest(400, "Campos inválidos en el cuerpo JSON: " + ex.getMessage());
        }
    }

    protected void handleError(HttpServletResponse res, Exception ex) throws IOException {
        if (ex instanceof Api.BadRequest bad) {
            Api.error(res, bad.status, bad.getMessage());
        } else if (ex instanceof SQLException sqlEx) {
            SqlErrors.handle(res, sqlEx);
        } else {
            Api.error(res, 500, "Error interno del servidor");
        }
    }
}
