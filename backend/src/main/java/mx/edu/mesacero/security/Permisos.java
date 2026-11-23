package mx.edu.mesacero.security;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Matriz de permisos por rol para /api/admin/*. Es lógica pura (sin servlet ni BD)
 * para poder probarla con pruebas unitarias.
 */
public final class Permisos {
    public static final String ADMIN = "administrador";
    public static final String MESERO = "mesero";
    public static final String CAJERO = "cajero";
    public static final String CLIENTE = "cliente";
    public static final Set<String> ROLES_VALIDOS = Set.of(CLIENTE, MESERO, CAJERO, ADMIN);

    private static final String PREFIJO = "/api/admin/";
    private static final Set<String> LECTURA = Set.of("GET");
    private static final Set<String> LECTURA_ESCRITURA = Set.of("GET", "POST", "PATCH");
    private static final Set<String> TODOS = Set.of("GET", "POST", "PUT", "PATCH", "DELETE");

    private static final Map<String, Set<String>> MESERO_MATRIZ = Map.of(
            "pedidos", LECTURA_ESCRITURA,
            "pedido-detalles", LECTURA_ESCRITURA,
            "comandas", LECTURA_ESCRITURA,
            "mesas", LECTURA,
            "productos", LECTURA,
            "categorias", LECTURA,
            "zonas", LECTURA,
            "reservas", LECTURA);

    private static final Map<String, Set<String>> CAJERO_MATRIZ = Map.of(
            "pagos", LECTURA_ESCRITURA,
            "turnos-caja", LECTURA_ESCRITURA,
            "pedidos", LECTURA,
            "pedido-detalles", LECTURA,
            "mesas", LECTURA,
            "productos", LECTURA,
            "categorias", LECTURA);

    private Permisos() {}

    /**
     * Devuelve el nombre del recurso (primer segmento tras /api/admin/) o null si la ruta
     * es sospechosa. Se construye con servletPath + pathInfo, nunca con getRequestURI.
     */
    public static String recurso(String servletPath, String pathInfo) {
        String ruta = (servletPath == null ? "" : servletPath) + (pathInfo == null ? "" : pathInfo);
        if (ruta.contains("..") || ruta.contains("%") || ruta.contains(";")
                || ruta.contains("\\") || ruta.contains("//") || ruta.contains("\0")) return null;
        if (!ruta.startsWith(PREFIJO)) return null;
        String resto = ruta.substring(PREFIJO.length());
        int barra = resto.indexOf('/');
        String recurso = barra < 0 ? resto : resto.substring(0, barra);
        if (recurso.isEmpty() || recurso.equals(".")) return null;
        return recurso;
    }

    /** ¿Puede este rol ejecutar este método HTTP sobre este recurso? */
    public static boolean permitido(String rol, String metodo, String recurso) {
        if (rol == null || metodo == null || recurso == null || recurso.isEmpty()) return false;
        String m = metodo.toUpperCase(Locale.ROOT);
        if (m.equals("HEAD")) m = "GET"; // HttpServlet atiende HEAD con doGet
        switch (rol) {
            case ADMIN:
                return TODOS.contains(m);
            case MESERO:
                return MESERO_MATRIZ.getOrDefault(recurso, Set.of()).contains(m);
            case CAJERO:
                return CAJERO_MATRIZ.getOrDefault(recurso, Set.of()).contains(m);
            default:
                return false; // cliente y cualquier rol desconocido: nada de /api/admin
        }
    }
}
