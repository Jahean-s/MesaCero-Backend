# Seguridad y roles del backend

Este documento describe cómo funciona la autenticación, quién puede hacer qué y qué limitaciones quedan. Va junto con `README_BACKEND.md`.

## 1. Variables de entorno

| Variable | Para qué sirve |
|---|---|
| `DB_PASSWORD` | Contraseña de PostgreSQL. Obligatoria: sin ella la aplicación no arranca. |
| `DB_URL`, `DB_USER` | Conexión. Por defecto `jdbc:postgresql://localhost:5432/mesa_cero` y `postgres`. |
| `API_TOKEN_SECRET` | Llave para firmar los tokens. Mínimo 32 caracteres. Si falta o es corta, el servidor arranca con una llave aleatoria y escribe un aviso en el log; los tokens dejan de valer cada vez que se reinicia Tomcat. |
| `API_ADMIN_KEY` | Llave de demostración, mínimo 24 caracteres. Solo sirve para crear la primera cuenta de administrador (ver sección 4). |
| `ALLOW_PLAINTEXT_PASSWORD` | Si vale `true`, se acepta el campo `password` en texto plano. Es para probar con curl. Sin esta variable, la contraseña debe ir cifrada en `encryptedPassword`. |
| `CORS_ORIGINS` | Orígenes del frontend, separados por coma. |
| `FRONTEND_URL` | Base del enlace de recuperación que se imprime en el log. Por defecto `http://localhost:4200`. |
| `RECOVERY_LOG_LINK` | Con `false` no se imprime el enlace de recuperación. |

Ninguna llave va en el código ni en el repositorio.

## 2. Permisos por rol en `/api/admin/*`

`AdminFilter` hace esto en cada petición:

1. Arma la ruta con `servletPath + pathInfo` (no con `getRequestURI`) y rechaza con 403 cualquier ruta que contenga `..`, `%`, `;`, `\` o `//`.
2. Valida la firma y la expiración del token.
3. Vuelve a consultar al usuario en la base. Si no existe o está desactivado, responde 401. El rol que vale es el de la base; el que viaja dentro del token se ignora.
4. Revisa la matriz. Si el rol no puede, responde 403.

| Rol | Permitido |
|---|---|
| administrador | Todo. |
| mesero | GET, POST y PATCH en `pedidos`, `pedido-detalles` y `comandas`. Solo GET en `mesas`, `productos`, `categorias`, `zonas` y `reservas`. |
| cajero | GET, POST y PATCH en `pagos` y `turnos-caja`. Solo GET en `pedidos`, `pedido-detalles`, `mesas`, `productos` y `categorias`. |
| cliente | Nada en `/api/admin`. |

Mesero y cajero nunca usan PUT ni DELETE. `reportes`, `usuarios`, `roles`, `carritos` y `carrito-items` son solo del administrador. La matriz está en `security/Permisos.java` y tiene pruebas unitarias.

Reglas que se aplican dentro de los servlets:

- Si un mesero crea un pedido o una comanda, `mesero_id` sale del token. Si lo manda en el cuerpo, responde 400.
- Un mesero que hace PATCH a un pedido solo puede cambiar `estado` y `notas`.
- Un cajero abre turno con `POST /turnos-caja {"apertura_efectivo": 500}`: `cajero_id` sale del token. Solo ve y cierra sus propios turnos.
- Al cobrar, `registrado_por` sale del token. Un cajero que cobra en efectivo sin mandar `turnoCajaId` usa su turno abierto; si manda uno ajeno, recibe 403.
- `GET /pedidos/cuentas?estado=&mesa_id=&solo_saldo=true` devuelve los pedidos con total, pagado y saldo (de `vw_cuenta_pedidos`) y sus renglones. Es un GET sobre `pedidos`, así que lo pueden usar mesero, cajero y administrador. La caja lo usa para elegir qué cobrar.
- `GET /turnos-caja/actual` devuelve el turno abierto del que pregunta, y `GET /turnos-caja/{id}/corte` devuelve la fila de `vw_cortes_caja`. Así el cajero ve su corte sin tener acceso a `reportes`.

Los cálculos de dinero siguen en la base (triggers y vistas). Los DAO no recalculan nada. Los mensajes de los triggers (`RAISE EXCEPTION`) ahora se devuelven en la respuesta 400, por ejemplo "El pago excede el total del pedido", porque el frontend los necesita para el cobro.

## 3. Usuarios

`/api/admin/usuarios` (solo administrador) tiene los cinco métodos: GET (lista y por id), POST, PUT, PATCH y DELETE. Roles válidos: `cliente`, `mesero`, `cajero`, `administrador`.

Ejemplo de alta:

```json
{ "nombre": "Ana López", "correo": "ana@mesacero.test", "telefono": "9511234567", "rol": "mesero", "password": "una-clave-larga-1" }
```

(El campo `password` solo funciona con `ALLOW_PLAINTEXT_PASSWORD=true`; desde el frontend se manda `encryptedPassword`.)

- Nunca se devuelve el hash. El POJO `Usuario` guarda el hash en un campo que Jackson ignora.
- Contraseña de 10 a 128 caracteres, también en el registro público.
- Un administrador no puede borrarse, desactivarse ni quitarse el rol a sí mismo, y no se puede dejar al sistema sin administrador activo.
- Un usuario con historial (turnos de caja, por ejemplo) no se puede borrar por las claves foráneas: responde 409. Lo correcto es desactivarlo.
- El formato del hash sigue siendo `pbkdf2_sha256$iteraciones$sal$hash`. Al verificar solo se aceptan entre 10 000 y 2 000 000 iteraciones.

## 4. Primera cuenta de administrador

`X-Admin-Key` ya no abre todo `/api/admin`. Solo vale para `POST /api/admin/usuarios` y únicamente mientras no exista ningún administrador activo. Después de crear el primero, la llave responde 403 en todo.

```powershell
curl.exe -X POST http://localhost:8080/mesacero-api/api/admin/usuarios `
  -H "X-Admin-Key: $env:API_ADMIN_KEY" -H "Content-Type: application/json" `
  -d '{\"nombre\":\"Admin\",\"correo\":\"admin@mesacero.test\",\"rol\":\"administrador\",\"password\":\"ClaveAdmin-2026\"}'
```

(Con `ALLOW_PLAINTEXT_PASSWORD=true` en Tomcat.)

## 5. Login

- Cualquier fallo responde 401 `{"error":"Credenciales inválidas"}`: correo inexistente, clave incorrecta o cuenta desactivada.
- Si el usuario no existe se calcula igual un hash falso, para que la respuesta tarde parecido.
- Tras 5 fallos en 10 minutos con la misma combinación correo + IP, responde 429 con `Retry-After`. Ni la clave correcta entra mientras dure el bloqueo.
- Se busca primero por correo y, si no hay, por teléfono (el de menor id).

## 6. Recuperar contraseña

- `POST /api/auth/forgot-password {"correo": "..."}` responde siempre 200 con el mismo mensaje. El trabajo se hace en segundo plano para que el tiempo de respuesta tampoco delate si el correo existe. Máximo 3 solicitudes por correo+IP cada 15 minutos (las demás se ignoran en silencio).
- En `tokens_recuperacion` se guarda solo el SHA-256 del token. El token vale 30 minutos y es de un solo uso; pedir uno nuevo invalida los anteriores.
- `POST /api/auth/reset-password {"token": "...", "password"|"encryptedPassword": "..."}` consume el token y cambia la contraseña en una sola transacción.
- No hay servicio de correo. El enlace se imprime en el log de Tomcat con el prefijo `[DESARROLLO] Enlace de recuperación`, con la forma `FRONTEND_URL/restablecer-contrasena?token=...`.

## 7. Endpoints del cliente

Requieren sesión (cualquier rol activo). El dueño siempre sale del token.

| Método y ruta | Qué hace |
|---|---|
| `GET /api/cliente/pedidos` | Mis pedidos con sus renglones. |
| `GET /api/cliente/pedidos/{id}` | Un pedido mío. Si es de otra persona, 404. |
| `POST /api/cliente/pedidos` | Crea mi pedido: `{"mesaId": 1, "items": [{"productoId": 3, "cantidad": 2}], "notas": "..."}`. Precios y totales los pone la base. |
| `GET /api/cliente/reservas` | Mis reservas. |

`POST /api/reservas` sigue siendo público, pero si trae `Authorization: Bearer`, la reserva queda ligada a esa persona y aparece en "mis reservas". Con un token inválido responde 401.

## 8. Cosas que cambiaron en comportamiento

- El JSON de error ya no incluye mensajes internos de Jackson.
- Los precios y montos rechazan más de 2 decimales y valores negativos (`productos`, `pagos`, `turnos-caja`).
- Los errores de `/api/admin` y `/api/cliente` salen en JSON (`{"error": "..."}`), no en la página HTML de Tomcat.
- `GET /api/admin/comandas` existe ahora (antes solo había POST) y la ruta acepta `/{id}`.
- Para mantener la compatibilidad con el frontend, el cuerpo de las comandas sigue en camelCase (`mesaId`, `productoId`).

## 9. Limitaciones que siguen

Se dejan por escrito para que nadie piense que ya están resueltas.

1. **El cifrado RSA no sustituye a HTTPS.** La llave pública se descarga por HTTP normal; quien controle el tráfico puede cambiarla. Un texto cifrado capturado se puede reenviar (replay) porque no lleva nonce ni hora. Sirve para que la contraseña no aparezca en claro en logs o proxies. En producción hay que poner TLS.
2. **El token no se revoca.** Dura 12 horas. Lo que sí se resolvió: el rol y el estado activo se leen de la base en cada petición, así que desactivar una cuenta o cambiarle el rol surte efecto de inmediato en `/api/admin`, `/api/cliente` y `/api/auth/me`. Lo que no: cambiar o restablecer la contraseña no cierra las sesiones que ya estaban abiertas.
3. **El límite de intentos vive en la memoria de Tomcat.** Se pierde al reiniciar y no se comparte entre instancias. Usa `getRemoteAddr()`; detrás de un proxy inverso todos los usuarios parecerían tener la misma IP y habría que ajustar esa parte.
4. **El registro público revela si un correo ya existe** (responde 409). La respuesta uniforme se aplicó a login y recuperación, no al registro.
5. **PBKDF2 usa 120 000 iteraciones.** OWASP recomienda hoy bastante más para PBKDF2-SHA256. Subir `ITERATIONS` en `PasswordHasher` es seguro: los hashes viejos siguen verificándose porque cada uno guarda su cuenta de iteraciones.
6. **El teléfono no es único** en la base. Si dos usuarios comparten teléfono, el login por teléfono toma el de menor id.
7. **Un cajero no puede marcar un pedido como completado**, porque la matriz le da solo lectura en `pedidos`. Quien cambia el estado es el mesero o el administrador.
8. **Sin correo real.** La recuperación depende del log del servidor.
9. **No hay límite de pedidos por cliente** ni CAPTCHA en `POST /api/reservas`.

## 10. Qué se probó

Ver `docs/PRUEBAS.md`.
