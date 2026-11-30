package mx.edu.mesacero.servlet;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.math.BigDecimal;
import java.time.Instant;
import mx.edu.mesacero.config.DatabasePool;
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
            Long actor=(Long)req.getAttribute("auth.userId");
            if(actor==null)throw new Api.BadRequest(401,"Inicia sesión");
            if(t.cajero_id!=null&&!actor.equals(t.cajero_id))throw new Api.BadRequest(403,"Solo puedes abrir tu propio turno");
            validarMonto(t.apertura_efectivo);
            if(t.cierre_declarado!=null||t.cerrado_en!=null||(t.estado!=null&&!"abierto".equals(t.estado)))throw new Api.BadRequest(400,"El turno debe iniciar abierto");
            t.cajero_id=actor;t.estado="abierto";
            TurnoCaja creado = dao.crear(t);
            res.setHeader("Location", req.getRequestURI() + "/" + creado.id);
            Api.send(res, 201, creado);
        } catch (Exception ex) { handleError(res, ex); }
    }

    @Override protected void doPut(HttpServletRequest req, HttpServletResponse res) throws IOException {
        try {
            long id = requiredId(req);
            TurnoCaja t=readModel(req,TurnoCaja.class);
            Long actor=(Long)req.getAttribute("auth.userId");
            if(actor==null)throw new Api.BadRequest(401,"Inicia sesión");
            if(!"cerrado".equals(t.estado)||t.cajero_id!=null||t.apertura_efectivo!=null)throw new Api.BadRequest(400,"Solo se permite cerrar el turno");
            validarMonto(t.cierre_declarado);
            try(var c=DatabasePool.conexion();var q=c.prepareStatement("UPDATE mesacero.turnos_caja SET estado='cerrado',cerrado_en=now(),cierre_declarado=? WHERE id=? AND cajero_id=? AND estado='abierto' RETURNING *")){
                q.setBigDecimal(1,t.cierre_declarado);q.setLong(2,id);q.setLong(3,actor);
                try(var rs=q.executeQuery()){if(!rs.next())throw new Api.BadRequest(409,"No hay un turno propio abierto con ese identificador");Api.send(res,200,Api.row(rs));}
            }
        } catch (Exception ex) { handleError(res, ex); }
    }

    private static void validarMonto(BigDecimal monto)throws Api.BadRequest{
        if(monto==null||monto.signum()<0||monto.stripTrailingZeros().scale()>2||monto.compareTo(new BigDecimal("9999999999.99"))>0)throw new Api.BadRequest(400,"Importe inválido");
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
