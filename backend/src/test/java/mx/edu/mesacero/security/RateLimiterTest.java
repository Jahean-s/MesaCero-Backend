package mx.edu.mesacero.security;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class RateLimiterTest {
    @Test void bloqueaAlQuintoFalloYSeLiberaConElTiempo() {
        AtomicLong reloj = new AtomicLong(1_000_000);
        RateLimiter rl = new RateLimiter(5, 10 * 60_000L, reloj::get);
        for (int i = 0; i < 4; i++) { rl.registrar("a|1.1.1.1"); reloj.addAndGet(1_000); }
        assertFalse(rl.bloqueado("a|1.1.1.1"));
        rl.registrar("a|1.1.1.1");
        assertTrue(rl.bloqueado("a|1.1.1.1"));
        assertTrue(rl.segundosRestantes("a|1.1.1.1") > 0);
        assertFalse(rl.bloqueado("a|2.2.2.2"));      // otra IP no se ve afectada
        assertFalse(rl.bloqueado("b|1.1.1.1"));      // otro correo tampoco
        reloj.addAndGet(10 * 60_000L);
        assertFalse(rl.bloqueado("a|1.1.1.1"));      // pasó la ventana
    }

    @Test void limpiarReiniciaElConteo() {
        RateLimiter rl = new RateLimiter(2, 60_000L);
        rl.registrar("k"); rl.registrar("k");
        assertTrue(rl.bloqueado("k"));
        rl.limpiar("k");
        assertFalse(rl.bloqueado("k"));
    }
}
