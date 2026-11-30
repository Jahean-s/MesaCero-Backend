package mx.edu.mesacero.security;
import java.sql.*;
import java.util.UUID;
import mx.edu.mesacero.config.DatabasePool;
import mx.edu.mesacero.http.Api;
public final class ContactProof {
    public static String start(String channel,String destination,String purpose)throws SQLException,Api.BadRequest{
        if(!"registro".equals(purpose)&&!"recuperacion".equals(purpose))throw new Api.BadRequest(400,"Propósito inválido");
        if(!"sms".equals(channel))throw new Api.BadRequest(400,"La verificación solo está disponible por SMS");
        String dest="+52"+ContactValidation.phone(destination);
        String id=UUID.randomUUID().toString(),hash=PasswordHasher.sha256Hex(id);
        try(Connection c=DatabasePool.conexion()){
            c.setAutoCommit(false);
            try{
                try(var lock=c.prepareStatement("SELECT pg_advisory_xact_lock(8341901)")){lock.executeQuery();}
                try(var cleanup=c.prepareStatement("DELETE FROM mesacero.verificaciones WHERE creado_en<now()-interval '1 day'")){cleanup.executeUpdate();}
                try(var q=c.prepareStatement("SELECT count(*) FILTER(WHERE destino=? AND creado_en>now()-interval '15 minutes') AS destino_count, count(*) FILTER(WHERE destino=? AND creado_en>now()-interval '60 seconds') AS reciente, count(*) FILTER(WHERE creado_en>now()-interval '1 hour') AS global_count FROM mesacero.verificaciones")){
                    q.setString(1,dest);q.setString(2,dest);try(var rs=q.executeQuery()){rs.next();if(rs.getInt(1)>=3||rs.getInt(2)>0||rs.getInt(3)>=100)throw new Api.BadRequest(429,"Espera antes de solicitar otro código");}
                }
                try(var q=c.prepareStatement("UPDATE mesacero.verificaciones SET consumido=true WHERE destino=? AND canal='sms' AND NOT consumido")){
                    q.setString(1,dest);q.executeUpdate();
                }
                try(var q=c.prepareStatement("INSERT INTO mesacero.verificaciones(id_hash,destino,canal,proposito) VALUES (?,?,?,?)")){
                    q.setString(1,hash);q.setString(2,dest);q.setString(3,channel);q.setString(4,purpose);q.executeUpdate();
                }
                c.commit();
            }catch(SQLException|Api.BadRequest e){c.rollback();throw e;}
        }
        String sid=VerifyProvider.send(dest,channel);
        try(Connection c=DatabasePool.conexion();var q=c.prepareStatement("UPDATE mesacero.verificaciones SET sid=? WHERE id_hash=?")){
            q.setString(1,sid);q.setString(2,hash);q.executeUpdate();
        }
        return id;
    }
    private static String hash(String id)throws Api.BadRequest{
        if(id==null||!id.matches("[0-9a-fA-F-]{36}"))throw new Api.BadRequest(400,"Solicitud de verificación inválida");
        return PasswordHasher.sha256Hex(id);
    }
    public static void verify(String id,String code)throws SQLException,Api.BadRequest{
        String hash=hash(id);
        if(code==null||!code.matches("[0-9]{6}"))throw new Api.BadRequest(400,"Introduce el código de seis dígitos");
        String sid;
        try(Connection c=DatabasePool.conexion();var q=c.prepareStatement("UPDATE mesacero.verificaciones SET intentos=intentos+1 WHERE id_hash=? AND canal='sms' AND NOT consumido AND NOT verificado AND intentos<5 AND expira_en>now() AND sid IS NOT NULL RETURNING sid")){
            q.setString(1,hash);try(var rs=q.executeQuery()){if(!rs.next())throw new Api.BadRequest(400,"Solicitud vencida o agotada. Solicita un nuevo código");sid=rs.getString(1);}
        }
        if(!VerifyProvider.check(sid,code))throw new Api.BadRequest(400,"Código incorrecto o vencido");
        try(Connection c=DatabasePool.conexion();var q=c.prepareStatement("UPDATE mesacero.verificaciones SET verificado=true WHERE id_hash=? AND NOT consumido AND expira_en>now()")){
            q.setString(1,hash);if(q.executeUpdate()!=1)throw new Api.BadRequest(400,"Solicitud vencida");
        }
    }
    public static void consume(Connection c,String id,String destination,String channel,String purpose)throws SQLException,Api.BadRequest{
        try(var q=c.prepareStatement("UPDATE mesacero.verificaciones SET consumido=true WHERE id_hash=? AND destino=? AND canal=? AND proposito=? AND verificado AND NOT consumido AND expira_en>now()")){
            q.setString(1,hash(id));q.setString(2,destination);q.setString(3,channel);q.setString(4,purpose);
            if(q.executeUpdate()!=1)throw new Api.BadRequest(400,"Debes verificar el contacto actual antes de continuar");
        }
    }
}