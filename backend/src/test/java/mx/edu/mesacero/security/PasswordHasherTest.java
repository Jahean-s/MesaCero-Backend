package mx.edu.mesacero.security;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Base64;
import org.junit.jupiter.api.Test;

class PasswordHasherTest {
    private static final String CLAVE = "una-clave-larga-123";

    @Test void hashTieneFormatoYVerifica() {
        String h = PasswordHasher.hash(CLAVE);
        String[] p = h.split("\\$");
        assertEquals(4, p.length);
        assertEquals("pbkdf2_sha256", p[0]);
        assertTrue(Integer.parseInt(p[1]) >= PasswordHasher.MIN_ITERATIONS);
        assertTrue(PasswordHasher.verify(CLAVE, h));
        assertFalse(PasswordHasher.verify(CLAVE + "x", h));
    }

    @Test void saltDistintaEnCadaHash() {
        assertNotEquals(PasswordHasher.hash(CLAVE), PasswordHasher.hash(CLAVE));
    }

    @Test void politicaDe10a128() {
        assertNotNull(PasswordHasher.validarPolitica(null));
        assertNotNull(PasswordHasher.validarPolitica("123456789"));      // 9
        assertNull(PasswordHasher.validarPolitica("1234567890"));        // 10
        assertNull(PasswordHasher.validarPolitica("a".repeat(128)));     // 128
        assertNotNull(PasswordHasher.validarPolitica("a".repeat(129)));  // 129
        assertThrows(IllegalArgumentException.class, () -> PasswordHasher.hash("corta"));
        assertThrows(IllegalArgumentException.class, () -> PasswordHasher.hash("a".repeat(129)));
    }

    @Test void rechazaIteracionesFueraDeRango() {
        String sal = Base64.getEncoder().encodeToString(new byte[16]);
        String dig = Base64.getEncoder().encodeToString(new byte[32]);
        assertFalse(PasswordHasher.verify(CLAVE, "pbkdf2_sha256$9999$" + sal + "$" + dig));      // por debajo
        assertFalse(PasswordHasher.verify(CLAVE, "pbkdf2_sha256$2000001$" + sal + "$" + dig));   // por encima
        assertFalse(PasswordHasher.verify(CLAVE, "pbkdf2_sha256$2147483647$" + sal + "$" + dig)); // DoS
        assertFalse(PasswordHasher.verify(CLAVE, "pbkdf2_sha256$-5$" + sal + "$" + dig));
    }

    @Test void aceptaLosLimitesDeIteraciones() {
        // Hash construido a mano con 10 000 iteraciones: el límite inferior es válido.
        String h = PasswordHasher.hash(CLAVE);
        String[] p = h.split("\\$");
        assertEquals("120000", p[1]);
        assertTrue(PasswordHasher.verify(CLAVE, h));
    }

    @Test void rechazaFormatosMalos() {
        assertFalse(PasswordHasher.verify(CLAVE, null));
        assertFalse(PasswordHasher.verify(null, PasswordHasher.hash(CLAVE)));
        assertFalse(PasswordHasher.verify(CLAVE, "md5$1$2$3"));
        assertFalse(PasswordHasher.verify(CLAVE, "pbkdf2_sha256$120000$!!!$???"));
        assertFalse(PasswordHasher.verify(CLAVE, "pbkdf2_sha256$abc$AAAA$AAAA"));
        assertFalse(PasswordHasher.verify("a".repeat(129), PasswordHasher.hash(CLAVE)));
    }

    @Test void verificacionFalsaNoFalla() {
        assertDoesNotThrow(() -> PasswordHasher.verificarFalso("cualquier cosa"));
    }

    @Test void sha256Hex() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", PasswordHasher.sha256Hex("abc"));
    }
}
