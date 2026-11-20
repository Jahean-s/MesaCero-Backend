package mx.edu.mesacero.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
public class TurnoCaja {
    public Long id;
    public Long cajero_id;
    public BigDecimal apertura_efectivo;
    public BigDecimal cierre_declarado;
    public String abierto_en;
    public String cerrado_en;
    public String estado;
    public String actualizado_en;
}
