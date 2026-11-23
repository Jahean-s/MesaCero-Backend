# Frontend Angular: sesión, roles y pantallas conectadas

Esto describe lo que cambió en `frontend/` en la segunda parte. Los permisos reales viven en el backend (ver `SEGURIDAD_Y_ROLES.md`); el frontend solo evita mostrar cosas que el servidor va a rechazar.

## Cómo correrlo

```powershell
cd frontend
npm install
npm start          # http://localhost:4200, con proxy /api -> http://localhost:8080/mesacero-api
```

Tomcat tiene que estar encendido con las variables de entorno del backend. Si abres la página por HTTP desde otra máquina (no `localhost`), el navegador no ofrece `crypto.subtle` y no se puede cifrar la contraseña: el login muestra un error en vez de mandarla en claro.

## Sesión

- `SesionService` guarda token y usuario en `sessionStorage` (se borra al cerrar la pestaña).
- `authInterceptor` agrega `Authorization: Bearer` solo a `/api/admin/*`, `/api/cliente/*`, `/api/auth/me` y al `POST /api/reservas`. El catálogo y el estado de mesas no llevan token.
- Si una de esas llamadas responde 401 o 403, el interceptor cierra la sesión y manda a `/personal/acceso` (si estabas en el área del personal o admin) o a `/acceso`, con el aviso correspondiente.
- `rolesGuard` protege las rutas. Antes de entrar llama a `GET /api/auth/me`, así que el rol que cuenta es el vigente en la base y no el que quedó guardado en el navegador.

| Ruta | Roles |
|---|---|
| `/personal/mesas` | mesero, cajero, administrador |
| `/personal/pedido`, `/personal/cocina` | mesero, administrador |
| `/personal/cobrar`, `/personal/cierre` | cajero, administrador |
| `/admin/*` (incluye `/admin/personal`) | administrador |

## Qué hace cada pantalla ahora

- **Pedido (mesero):** `POST /api/admin/comandas`. Elige mesa, productos y notas; `mesero_id` lo pone el servidor.
- **Cocina:** `GET /api/admin/comandas` con sus renglones, se refresca cada 15 segundos. Los botones cambian el estado con `PATCH /api/admin/pedidos/{id}`.
- **Cobrar (cajero):** lista de `GET /api/admin/pedidos/cuentas?solo_saldo=true` (total, pagado y saldo salen de `vw_cuenta_pedidos`). Si no hay turno abierto, permite abrirlo. El cobro es `POST /api/admin/pagos`; el servidor decide si el monto cabe en el saldo y si el efectivo tiene turno.
- **Cierre de caja:** `GET /turnos-caja/actual`, el corte de `vw_cortes_caja` (efectivo esperado) y `PATCH /turnos-caja/{id}` con el efectivo contado. Al cerrar se muestra la diferencia.
- **Carrito y finalizar (cliente):** con sesión, `POST /api/cliente/pedidos`. Sin sesión se pide iniciar sesión; ya no se guardan pedidos locales.
- **Mis pedidos y Mis reservas:** `GET /api/cliente/pedidos` y `/api/cliente/reservas`. La reserva se envía al servidor y se espera la respuesta; si la mesa ya está tomada en ese horario, se va a la pantalla de mesa no disponible.
- **Recuperar contraseña:** `/recuperar` pide el correo; `/restablecer-contrasena?token=...` define la nueva. En desarrollo el enlace sale en el log de Tomcat.
- **Administración de personal:** `/admin/personal` crea cuentas de mesero, cajero o administrador, lista las cuentas y activa o desactiva (no borra). Tu propia cuenta no tiene botón.

## Lo que se quitó

- El texto plano como respaldo cuando no hay `crypto.subtle`.
- Las comandas, cobros y cierres simulados, y la etiqueta "PROTOTIPO · DATOS DE DEMOSTRACIÓN".
- `comandas.component.ts`, que no estaba en ninguna ruta y registraba comandas falsas.
- Las rutas `/identidad` y `/nueva-clave` (el código de verificación por SMS no existe); redirigen a `/recuperar`.

## Limitaciones

- En `/admin/mesas`, el selector de estado sigue cambiando solo la vista local: el estado real lo deciden los pedidos y las reservas.
- `/admin/productos` solo lista; no hay formulario para crear o editar productos (el CRUD existe en la API).
- Los números del dashboard (ventas del día, ocupación) siguen siendo de ejemplo; las "Últimas órdenes", las reservas y el total de ventas sí son reales.
- Un cliente sin cuenta no puede hacer pedidos.
- Dos pestañas abiertas comparten sesión solo si se abrieron desde la misma pestaña (sessionStorage).
- La lista de cobro viene con `limit=100`, filtrando por saldo después de leer; con muchos pedidos antiguos puede quedar corta.
- No se probó en un navegador: ver `PRUEBAS.md`.
