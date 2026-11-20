package mx.edu.mesacero.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public class Mesa {
    public Long id;
    public Integer zona_id;
    public Integer numero;
    public Integer capacidad;
    public String estado_manual;
    public String actualizado_en;
}
