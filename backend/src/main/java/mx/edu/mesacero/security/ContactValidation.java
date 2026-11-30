package mx.edu.mesacero.security;
import mx.edu.mesacero.http.Api;
import java.util.Locale;
import java.nio.charset.StandardCharsets;
public final class ContactValidation {
    private ContactValidation(){}
    public static String email(String s) throws Api.BadRequest {
        s=s==null?"":s.trim().toLowerCase(Locale.ROOT);
        if(s.length()>180 || !s.matches("^[^\\s@]+@[^\\s@.]+(?:\\.[^\\s@.]+)+$"))
            throw new Api.BadRequest(400,"Correo electrónico inválido");
        return s;
    }
    public static String phone(String s) throws Api.BadRequest {
        s=s==null?"":s.trim().replaceAll("[\\s()\\-]","");
        if(s.startsWith("+52"))s=s.substring(3);
        if(!s.matches("[2-9][0-9]{9}") || s.matches("([0-9])\\1{9}"))throw new Api.BadRequest(400,"Teléfono mexicano inválido");
        return s;
    }
    public static void password(String s) throws Api.BadRequest {
        if(s==null||s.length()<8||s.length()>128||s.getBytes(StandardCharsets.UTF_8).length>190||!s.matches("(?s).*\\p{L}.*")||!s.matches("(?s).*\\d.*"))
            throw new Api.BadRequest(400,"Contraseña de 8 a 128 caracteres, con letras y números (máximo 190 bytes)");
    }
    public static String nombre(String s) throws Api.BadRequest {
        s=s==null?"":s.trim().replaceAll("\\s+"," ");
        if(s.length()<2||s.length()>120||!s.matches("[\\p{L}\\p{M}][\\p{L}\\p{M}\\s.'’\\-]*"))throw new Api.BadRequest(400,"Nombre inválido");
        return s;
    }
}