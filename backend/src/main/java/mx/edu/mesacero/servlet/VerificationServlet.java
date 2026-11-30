package mx.edu.mesacero.servlet;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.sql.*;
import java.util.Map;
import mx.edu.mesacero.config.DatabasePool;
import mx.edu.mesacero.http.*;
import mx.edu.mesacero.security.*;
@WebServlet("/api/verificacion/*")
public final class VerificationServlet extends HttpServlet {
    @Override protected void doPost(HttpServletRequest req,HttpServletResponse res)throws IOException{
        try{
            var b=Api.body(req);
            switch(req.getPathInfo()==null?"":req.getPathInfo()){
                case "/enviar" -> Api.send(res,201,Map.of("solicitud",ContactProof.start(b.path("canal").asText(),b.path("destino").asText(),b.path("proposito").asText("registro"))));
                case "/comprobar" -> {ContactProof.verify(b.path("solicitud").asText(),b.path("codigo").asText());Api.send(res,200,Map.of("verificado",true));}
                case "/recuperar" -> {
                    String correo=ContactValidation.email(b.path("correo").asText()),password=PayloadCrypto.resolvePassword(b);ContactValidation.password(password);
                    try(Connection c=DatabasePool.conexion()){c.setAutoCommit(false);try{
                        ContactProof.consume(c,b.path("solicitud").asText(),correo,"email","recuperacion");
                        try(var q=c.prepareStatement("UPDATE mesacero.usuarios SET password_hash=?,version_sesion=version_sesion+1 WHERE lower(btrim(correo))=? AND activo")){
                            q.setString(1,PasswordHasher.hash(password));q.setString(2,correo);q.executeUpdate();
                        }c.commit();
                    }catch(SQLException|Api.BadRequest e){c.rollback();throw e;}}
                    Api.send(res,200,Map.of("mensaje","Si existe una cuenta activa, la contraseña fue actualizada"));
                }
                default -> Api.error(res,404,"Ruta desconocida");
            }
        }catch(Api.BadRequest e){Api.error(res,e.status,e.getMessage());}catch(SQLException e){SqlErrors.handle(res,e);}
    }
}