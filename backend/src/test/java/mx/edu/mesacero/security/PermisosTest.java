package mx.edu.mesacero.security;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class PermisosTest {
    private static final List<String> TODOS_LOS_RECURSOS = List.of("categorias", "zonas", "mesas", "productos", "reservas",
            "pedidos", "pedido-detalles", "comandas", "pagos", "turnos-caja", "usuarios", "roles", "reportes",
            "carritos", "carrito-items");
    private static final List<String> METODOS = List.of("GET", "POST", "PUT", "PATCH", "DELETE");

    private static void esperar(String rol, String recurso, String... permitidos) {
        List<String> ok = List.of(permitidos);
        for (String m : METODOS) {
            assertEquals(ok.contains(m), Permisos.permitido(rol, m, recurso), rol + " " + m + " " + recurso);
        }
    }

    @Test void administradorPuedeTodo() {
        for (String r : TODOS_LOS_RECURSOS) esperar("administrador", r, "GET", "POST", "PUT", "PATCH", "DELETE");
    }

    @Test void meseroOperaPedidosYSoloLeeCatalogo() {
        for (String r : List.of("pedidos", "pedido-detalles", "comandas")) esperar("mesero", r, "GET", "POST", "PATCH");
        for (String r : List.of("mesas", "productos", "categorias", "zonas", "reservas")) esperar("mesero", r, "GET");
    }

    @Test void meseroNoTocaLoDemas() {
        for (String r : List.of("pagos", "turnos-caja", "usuarios", "roles", "reportes", "carritos", "carrito-items"))
            esperar("mesero", r);
    }

    @Test void cajeroOperaPagosYTurnosYSoloLeePedidos() {
        for (String r : List.of("pagos", "turnos-caja")) esperar("cajero", r, "GET", "POST", "PATCH");
        for (String r : List.of("pedidos", "pedido-detalles", "mesas", "productos", "categorias")) esperar("cajero", r, "GET");
    }

    @Test void cajeroNoTocaLoDemas() {
        for (String r : List.of("comandas", "zonas", "reservas", "usuarios", "roles", "reportes", "carritos", "carrito-items"))
            esperar("cajero", r);
    }

    @Test void clienteYRolesRarosNoEntran() {
        for (String r : TODOS_LOS_RECURSOS) { esperar("cliente", r); esperar("superusuario", r); }
        assertFalse(Permisos.permitido(null, "GET", "pedidos"));
        assertFalse(Permisos.permitido("mesero", null, "pedidos"));
        assertFalse(Permisos.permitido("mesero", "GET", null));
    }

    @Test void meseroNuncaUsaPutNiDelete() {
        for (String r : TODOS_LOS_RECURSOS) {
            assertFalse(Permisos.permitido("mesero", "PUT", r));
            assertFalse(Permisos.permitido("mesero", "DELETE", r));
            assertFalse(Permisos.permitido("cajero", "PUT", r));
            assertFalse(Permisos.permitido("cajero", "DELETE", r));
        }
    }

    @Test void headSeTrataComoGetYMetodosExtranosSeNiegan() {
        assertTrue(Permisos.permitido("mesero", "HEAD", "mesas"));
        assertFalse(Permisos.permitido("mesero", "HEAD", "pagos"));
        assertFalse(Permisos.permitido("mesero", "TRACE", "mesas"));
        assertFalse(Permisos.permitido("administrador", "TRACE", "mesas"));
        assertTrue(Permisos.permitido("mesero", "get", "mesas")); // sin importar mayúsculas
    }

    @Test void recursoSeSacaDeServletPathMasPathInfo() {
        assertEquals("pedidos", Permisos.recurso("/api/admin", "/pedidos"));
        assertEquals("pedidos", Permisos.recurso("/api/admin", "/pedidos/15"));
        assertEquals("turnos-caja", Permisos.recurso("/api/admin", "/turnos-caja/3/corte"));
    }

    @Test void rutasSospechosasSeNiegan() {
        assertNull(Permisos.recurso("/api/admin", "/pedidos/../usuarios"));
        assertNull(Permisos.recurso("/api/admin", "/pedidos/%2e%2e/usuarios"));
        assertNull(Permisos.recurso("/api/admin", "/pedidos;x=1/../usuarios"));
        assertNull(Permisos.recurso("/api/admin", "/pedidos/..;/usuarios"));
        assertNull(Permisos.recurso("/api/admin", "//usuarios"));
        assertNull(Permisos.recurso("/api/admin", "/pedidos\\..\\usuarios"));
        assertNull(Permisos.recurso("/api/admin", "/"));
        assertNull(Permisos.recurso("/api/admin", null));
        assertNull(Permisos.recurso("/api/otro", "/pedidos"));
    }

    @Test void nombreDeRecursoEsExacto() {
        assertFalse(Permisos.permitido("mesero", "GET", "Pedidos"));
        assertFalse(Permisos.permitido("mesero", "GET", "pedidos2"));
        assertFalse(Permisos.permitido("mesero", "GET", ""));
    }
}
