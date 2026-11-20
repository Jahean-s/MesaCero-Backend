package mx.edu.mesacero.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
public class Producto {
    public Long id;
    public Integer categoria_id;
    public String nombre;
    public String descripcion;
    public BigDecimal precio;
    public String foto_url;
    public String etiqueta;
    public Boolean disponible;
    public Boolean activo;
    public Integer orden;
    public String creado_en;
    public String actualizado_en;
}
