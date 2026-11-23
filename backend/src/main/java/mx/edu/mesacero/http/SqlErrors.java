package mx.edu.mesacero.http;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class SqlErrors {
    private static final Logger LOG = Logger.getLogger(SqlErrors.class.getName());
    private SqlErrors() {}

    public static void handle(HttpServletResponse res, SQLException ex) throws IOException {
        String state = ex.getSQLState();
        if ("23505".equals(state) || "23P01".equals(state)) {
            Api.error(res, 409, "Conflicto: ya existe ese registro o hay una reserva superpuesta");
        } else if ("23503".equals(state)) {
            Api.error(res, 409, "Conflicto con un registro relacionado (clave externa)");
        } else if ("P0001".equals(state)) {
            // Mensajes escritos por el equipo en los triggers (RAISE EXCEPTION): reglas de negocio, no datos internos.
            String msg = (ex instanceof org.postgresql.util.PSQLException p && p.getServerErrorMessage() != null)
                    ? p.getServerErrorMessage().getMessage() : null;
            Api.error(res, 400, msg != null && msg.length() <= 200 ? msg : "Estado de negocio inválido; verifica la petición");
        } else if (state != null && (state.startsWith("22") || state.equals("23502") || state.equals("23514"))) {
            Api.error(res, 400, "Datos o estado de negocio inválidos; verifica la petición");
        } else {
            LOG.log(Level.SEVERE, "Fallo de SQL", ex);
            Api.error(res, 500, "Error interno de base de datos");
        }
    }
}
