package mx.edu.mesacero.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public class Reserva {
    public Long id;
    public Long usuario_id;
    public Long mesa_id;
    public String nombre_contacto;
    public String telefono_contacto;
    public Integer personas;
    public String inicio;
    public String fin;
    public String estado;
    public String notas;
    public String creado_en;
    public String actualizado_en;
}
