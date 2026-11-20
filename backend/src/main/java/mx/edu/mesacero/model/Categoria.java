package mx.edu.mesacero.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public class Categoria {
    public Integer id;
    public String nombre;
    public Integer orden;
    public Boolean activa;
    public String actualizado_en;
}
