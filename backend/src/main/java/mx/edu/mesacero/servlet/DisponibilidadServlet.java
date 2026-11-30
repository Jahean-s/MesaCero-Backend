package mx.edu.mesacero.servlet;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.sql.*;
import java.time.*;
import java.util.*;
import mx.edu.mesacero.config.DatabasePool;
import mx.edu.mesacero.http.*;
@WebServlet("/api/disponibilidad")
public final class DisponibilidadServlet extends HttpServlet{
    @Override protected void doGet(HttpServletRequest req,HttpServletResponse res)throws IOException{
        try{
            var inicio=OffsetDateTime.parse(req.getParameter("inicio"));var fin=OffsetDateTime.parse(req.getParameter("fin"));int personas=Integer.parseInt(req.getParameter("personas"));
            if(!inicio.isAfter(OffsetDateTime.now())||!fin.isAfter(inicio)||Duration.between(inicio,fin).toHours()>8||personas<1||personas>30)throw new IllegalArgumentException();
            try(Connection c=DatabasePool.conexion();var q=c.prepareStatement("SELECT v.id,v.numero,v.capacidad,v.zona,v.fuera_servicio, 'disponible' AS estado FROM mesacero.vw_estado_mesas v WHERE NOT v.fuera_servicio AND v.capacidad>=? AND NOT EXISTS(SELECT 1 FROM mesacero.reservas r WHERE r.mesa_id=v.id AND r.estado IN ('pendiente','confirmada') AND r.inicio<? AND r.fin>?) ORDER BY v.numero")){
                q.setInt(1,personas);q.setObject(2,fin);q.setObject(3,inicio);var rows=new ArrayList<Map<String,Object>>();try(var rs=q.executeQuery()){while(rs.next())rows.add(Api.row(rs));}Api.send(res,200,rows);
            }
        }catch(SQLException e){SqlErrors.handle(res,e);}catch(RuntimeException e){Api.error(res,400,"Fecha, hora o número de personas inválidos");}
    }
}