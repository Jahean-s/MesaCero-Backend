package mx.edu.mesacero.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
public class PedidoDetalle {
    public Long id;
    public Long pedido_id;
    public Long producto_id;
    public Integer cantidad;
    public BigDecimal precio_unitario;
    public BigDecimal subtotal;
    public String observaciones;
}
