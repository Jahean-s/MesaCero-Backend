package mx.edu.mesacero.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public class Zona {
    public Integer id;
    public String nombre;
    public String descripcion;
    public Boolean activa;
    public String actualizado_en;
}
