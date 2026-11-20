package mx.edu.mesacero.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public class Carrito {
    public Long id;
    public Long usuario_id;
    public String sesion_anonima_hash;
    public String estado;
    public String creado_en;
    public String actualizado_en;
}
