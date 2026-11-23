package mx.edu.mesacero.config;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;

@WebListener
public class AppContextListener implements ServletContextListener {
    @Override public void contextInitialized(ServletContextEvent event) {
        DatabasePool.iniciar();
        mx.edu.mesacero.security.TokenService.init(); // avisa en el log si API_TOKEN_SECRET es débil
        mx.edu.mesacero.security.RecuperacionService.iniciar();
        String key = System.getenv("API_ADMIN_KEY");
        if (key == null || key.length() < 24) {
            event.getServletContext().log("MesaCero: API_ADMIN_KEY ausente o menor a 24 caracteres; no se podrá crear la primera cuenta con X-Admin-Key");
        }
        if (mx.edu.mesacero.security.PayloadCrypto.permitirTextoPlano()) {
            event.getServletContext().log("MesaCero: ADVERTENCIA ALLOW_PLAINTEXT_PASSWORD=true (solo para pruebas, no producción)");
        }
        event.getServletContext().log("MesaCero: pool PostgreSQL inicializado");
    }

    @Override public void contextDestroyed(ServletContextEvent event) {
        mx.edu.mesacero.security.RecuperacionService.cerrar();
        DatabasePool.cerrar();
    }
}
