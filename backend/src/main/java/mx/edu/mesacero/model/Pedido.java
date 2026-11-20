package mx.edu.mesacero.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
public class Pedido {
    public Long id;
    public Long mesa_id;
    public Long usuario_id;
    public Long mesero_id;
    public Long reserva_id;
    public String estado;
    public BigDecimal subtotal;
    public BigDecimal total;
    public String notas;
    public String creado_en;
    public String actualizado_en;
}
