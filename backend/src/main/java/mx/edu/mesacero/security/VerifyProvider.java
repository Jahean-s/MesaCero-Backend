package mx.edu.mesacero.security;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.logging.Logger;
import com.fasterxml.jackson.databind.JsonNode;
import mx.edu.mesacero.http.Api;
public final class VerifyProvider {
    private static final Logger LOG=Logger.getLogger(VerifyProvider.class.getName());
    private static final HttpClient CLIENT=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private static String env(String k)throws Api.BadRequest{
        String s=System.getenv(k);
        if(s==null||s.isBlank()){
            LOG.warning("Twilio: variable de entorno ausente o vacia: "+k);
            throw new Api.BadRequest(503,"Servicio de verificación no configurado");
        }
        return s.strip();
    }
    private static void validate(String key,String value,String pattern)throws Api.BadRequest{
        if(!value.matches(pattern)){
            LOG.warning("Twilio: formato invalido de "+key+" (longitud="+value.length()+")");
            throw new Api.BadRequest(503,"Servicio de verificación no configurado");
        }
    }
    private static String enc(String s){return URLEncoder.encode(s,StandardCharsets.UTF_8);}
    private static JsonNode call(String endpoint,String form,boolean check)throws Api.BadRequest{
        String service=env("TWILIO_VERIFY_SERVICE_SID"),account=env("TWILIO_ACCOUNT_SID"),token=env("TWILIO_AUTH_TOKEN");
        validate("TWILIO_VERIFY_SERVICE_SID",service,"VA[0-9a-fA-F]{32}");
        validate("TWILIO_ACCOUNT_SID",account,"AC[0-9a-fA-F]{32}");
        validate("TWILIO_AUTH_TOKEN",token,"[0-9a-fA-F]{32}");
        try{
            String basic=Base64.getEncoder().encodeToString((account+":"+token).getBytes(StandardCharsets.UTF_8));
            var req=HttpRequest.newBuilder(URI.create("https://verify.twilio.com/v2/Services/"+service+"/"+endpoint))
                .timeout(Duration.ofSeconds(15)).header("Authorization","Basic "+basic)
                .header("Content-Type","application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(form)).build();
            var response=CLIENT.send(req,HttpResponse.BodyHandlers.ofString());
            int status=response.statusCode();
            if(status<200||status>=300){
                int code=-1;
                try{code=Api.JSON.readTree(response.body()).path("code").asInt(-1);}catch(Exception ignored){}
                LOG.warning("Twilio: operacion="+endpoint+", HTTP="+status+", codigo="+code);
            }else{LOG.info("Twilio: operacion="+endpoint+", HTTP="+status);}
            if(status==429)throw new Api.BadRequest(429,"Demasiados intentos. Espera antes de volver a solicitar un código");
            if(check&&(status==400||status==404))throw new Api.BadRequest(400,"Código incorrecto o vencido");
            if(status<200||status>=300)throw new Api.BadRequest(503,"No se pudo completar la verificación. Revisa la configuración del proveedor o inténtalo más tarde");
            return Api.JSON.readTree(response.body());
        }catch(Api.BadRequest e){throw e;}catch(InterruptedException e){Thread.currentThread().interrupt();throw new Api.BadRequest(503,"Verificación interrumpida");}
        catch(Exception e){LOG.warning("Twilio: fallo de comunicacion: "+e.getClass().getSimpleName());throw new Api.BadRequest(503,"Servicio de verificación no disponible");}
    }
    public static String send(String to,String channel)throws Api.BadRequest{
        if(!"sms".equals(channel))throw new Api.BadRequest(400,"La verificación solo está disponible por SMS");
        var r=call("Verifications","To="+enc(to)+"&Channel="+enc(channel),false);
        String sid=r.path("sid").asText("");
        if(!sid.matches("VE[0-9a-fA-F]{32}"))throw new Api.BadRequest(503,"No se recibió una verificación válida");
        return sid;
    }
    public static boolean check(String sid,String code)throws Api.BadRequest{
        return "approved".equals(call("VerificationCheck","VerificationSid="+enc(sid)+"&Code="+enc(code),true).path("status").asText());
    }
}