package mx.edu.mesacero.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Usuario del sistema. El hash de contraseña vive solo en {@link #passwordHash}, que Jackson ignora
 * (ni se lee del JSON de entrada ni se escribe en el de salida): el hash nunca sale por la API.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class Usuario {
    public Long id;
    public Integer rol_id;
    public String rol;
    public String nombre;
    public String correo;
    public String telefono;
    public Boolean activo;
    public String creado_en;
    public String actualizado_en;

    @JsonIgnore
    public String passwordHash;
}
