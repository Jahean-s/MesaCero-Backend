# Pruebas

## Unitarias (JUnit 5)

`backend/src/test/java/mx/edu/mesacero/security/`:

- `PasswordHasherTest`: formato del hash, sal distinta, política de 10 a 128, límites de iteraciones, formatos malos, SHA-256.
- `PermisosTest`: la matriz completa rol por método por recurso, extracción de la ruta, rutas con `..`, `%`, `;`, `//`.
- `RateLimiterTest`: bloqueo al quinto fallo, ventana de tiempo, clave por correo+IP.

Se ejecutan con `mvn test` (o `mvn clean package`, que las incluye).

## Integración (`scripts/probar_api.py`)

Python 3.9+ sin instalar nada. Si instalas `pip install cryptography`, el script cifra las contraseñas con RSA-OAEP como lo hace el frontend; sin esa librería usa texto plano y el servidor necesita `ALLOW_PLAINTEXT_PASSWORD=true`.

Usa una base de pruebas: crea usuarios, mesas, productos, pedidos y reservas con sufijo aleatorio y no los borra.

```powershell
$env:API_ADMIN_KEY = "<la misma llave que Tomcat>"    # solo si aún no hay administrador
python scripts\probar_api.py --base http://localhost:8080/mesacero-api --log "C:\ruta\tomcat\logs\catalina.AAAA-MM-DD.log"
python scripts\probar_api.py --estricto ...            # con Tomcat SIN ALLOW_PLAINTEXT_PASSWORD
```

Cubre: acceso sin sesión, primera cuenta con X-Admin-Key, CRUD de usuarios, auto-protección del administrador, login (mensajes iguales, tiempos, bloqueo 429, teléfono), la matriz de roles completa contra el servidor (225 combinaciones), trucos de ruta, tokens alterados, cambio de rol y desactivación con el mismo token, validaciones de dinero, comandas y pedidos del mesero, turnos y cobros del cajero, pedidos y reservas del cliente, recuperación de contraseña y borrado de usuarios.

## Frontend

- `npm run build` (producción) y `ng build --configuration development` compilan sin errores.
- No hay pruebas automáticas de Angular ni se ejecutó la interfaz en un navegador. La lista para probar a mano está en `docs/FRONTEND.md` y en la guía de entrega: entrar como mesero, cajero, administrador y cliente y recorrer sus pantallas.
