package mx.edu.mesacero.security;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.LongSupplier;

/** Ventana deslizante en memoria: máximo N eventos por clave dentro de una ventana de tiempo. */
public final class RateLimiter {
    private static final int MAX_CLAVES = 10_000;
    private final int maximo;
    private final long ventanaMs;
    private final LongSupplier reloj;
    private final Map<String, ArrayDeque<Long>> eventos = new HashMap<>();

    public RateLimiter(int maximo, long ventanaMs) { this(maximo, ventanaMs, System::currentTimeMillis); }

    public RateLimiter(int maximo, long ventanaMs, LongSupplier reloj) {
        this.maximo = maximo;
        this.ventanaMs = ventanaMs;
        this.reloj = reloj;
    }

    public synchronized boolean bloqueado(String clave) {
        ArrayDeque<Long> q = vigentes(clave);
        return q != null && q.size() >= maximo;
    }

    public synchronized void registrar(String clave) {
        if (eventos.size() >= MAX_CLAVES) purgar();
        eventos.computeIfAbsent(clave, k -> new ArrayDeque<>()).addLast(reloj.getAsLong());
    }

    public synchronized void limpiar(String clave) { eventos.remove(clave); }

    /** Segundos hasta que se libere el bloqueo (mínimo 1 si sigue bloqueado). */
    public synchronized long segundosRestantes(String clave) {
        ArrayDeque<Long> q = vigentes(clave);
        if (q == null || q.size() < maximo) return 0;
        long libera = q.peekFirst() + ventanaMs - reloj.getAsLong();
        return Math.max(1, (libera + 999) / 1000);
    }

    private ArrayDeque<Long> vigentes(String clave) {
        ArrayDeque<Long> q = eventos.get(clave);
        if (q == null) return null;
        long limite = reloj.getAsLong() - ventanaMs;
        while (!q.isEmpty() && q.peekFirst() <= limite) q.removeFirst();
        if (q.isEmpty()) { eventos.remove(clave); return null; }
        return q;
    }

    private void purgar() {
        long limite = reloj.getAsLong() - ventanaMs;
        for (Iterator<Map.Entry<String, ArrayDeque<Long>>> it = eventos.entrySet().iterator(); it.hasNext(); ) {
            ArrayDeque<Long> q = it.next().getValue();
            while (!q.isEmpty() && q.peekFirst() <= limite) q.removeFirst();
            if (q.isEmpty()) it.remove();
        }
        if (eventos.size() >= MAX_CLAVES) eventos.clear(); // último recurso contra crecimiento sin límite
    }
}
