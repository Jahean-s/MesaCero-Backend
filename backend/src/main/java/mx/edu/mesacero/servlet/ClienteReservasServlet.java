package mx.edu.mesacero.servlet;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.sql.*;
import java.util.*;
import mx.edu.mesacero.config.DatabasePool;
import mx.edu.mesacero.http.*;
import mx.edu.mesacero.security.TokenService;
@WebServlet("/api/cliente/reservas")
public final class ClienteReservasServlet extends HttpServlet {
    @Override protected void doGet(HttpServletRequest req,HttpServletResponse res)throws IOException{
        String h=req.getHeader("Authorization");var c=h!=null&&h.startsWith("Bearer ")?TokenService.verify(h.substring(7).trim()):null;
        if(c==null){Api.error(res,401,"Inicia sesión");return;}if(!"cliente".equals(c.rol())){Api.error(res,403,"Cuenta de cliente requerida");return;}
        try(Connection conn=DatabasePool.conexion();var q=conn.prepareStatement("SELECT * FROM mesacero.vw_reservas_detalle WHERE usuario_id=? ORDER BY inicio DESC LIMIT 200")){
            q.setLong(1,c.userId());var rows=new ArrayList<Map<String,Object>>();try(var rs=q.executeQuery()){while(rs.next())rows.add(Api.row(rs));}Api.send(res,200,rows);
        }catch(SQLException e){SqlErrors.handle(res,e);}
    }
}