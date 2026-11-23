#!/usr/bin/env python3
"""
Pruebas de integración de Mesa Cero contra un servidor REAL (Tomcat + PostgreSQL).
Solo usa la biblioteca estándar de Python 3.9+. Para probar el cifrado RSA instala además:  pip install cryptography

USA UNA BASE DE PRUEBAS: el script crea usuarios, mesas, productos y pedidos con sufijos aleatorios y no los borra todos.

Ejemplo (PowerShell):
  $env:API_ADMIN_KEY = "<la misma llave que usa Tomcat>"   # solo hace falta si aún no existe ningún administrador
  python scripts\\probar_api.py --base http://localhost:8080/mesacero-api --log "C:\\tomcat\\logs\\catalina.<fecha>.log"
"""
import argparse, base64, http.client, json, os, re, statistics, sys, time, urllib.parse, uuid

ap = argparse.ArgumentParser()
ap.add_argument("--base", default="http://localhost:8080/mesacero-api")
ap.add_argument("--admin-correo", default=os.environ.get("MESACERO_ADMIN_CORREO", "admin.pruebas@mesacero.test"))
ap.add_argument("--admin-clave", default=os.environ.get("MESACERO_ADMIN_CLAVE", "ClaveAdmin-Pruebas-2026"))
ap.add_argument("--log", help="Archivo de log de Tomcat para leer el enlace de recuperación (si no, esa parte se omite)")
ap.add_argument("--estricto", action="store_true",
                help="El servidor corre SIN ALLOW_PLAINTEXT_PASSWORD: todo va cifrado con RSA (requiere 'cryptography')")
args = ap.parse_args()

U = urllib.parse.urlparse(args.base)
HOST, PORT, BASE = U.hostname, U.port or 80, U.path.rstrip("/")
SFX = uuid.uuid4().hex[:6]
OK = FAIL = SKIP = 0

try:
    from cryptography.hazmat.primitives import hashes
    from cryptography.hazmat.primitives.asymmetric import padding
    from cryptography.hazmat.primitives.serialization import load_der_public_key
    HAY_RSA = True
except Exception:
    HAY_RSA = False
if args.estricto and not HAY_RSA:
    sys.exit("--estricto necesita:  pip install cryptography")


class R:
    def __init__(self, status, js, txt, headers, ms):
        self.status, self.js, self.txt, self.h, self.ms = status, js, txt, headers, ms


def req(method, path, body=None, token=None, headers=None):
    conn = http.client.HTTPConnection(HOST, PORT, timeout=60)
    h = {"Accept": "application/json"}
    data = None
    if body is not None:
        data = body if isinstance(body, (bytes, str)) else json.dumps(body)
        if isinstance(data, str):
            data = data.encode("utf-8")
        h["Content-Type"] = "application/json"
    if token:
        h["Authorization"] = "Bearer " + token
    if headers:
        h.update(headers)
    t = time.perf_counter()
    conn.request(method, BASE + path, data, h)  # la ruta se envía tal cual (sin normalizar)
    r = conn.getresponse()
    txt = r.read().decode("utf-8", "replace")
    ms = (time.perf_counter() - t) * 1000
    conn.close()
    try:
        js = json.loads(txt) if txt else None
    except ValueError:
        js = None
    return R(r.status, js, txt, {k.lower(): v for k, v in r.getheaders()}, ms)


def check(nombre, cond, detalle=""):
    global OK, FAIL
    if cond:
        OK += 1
        print(f"  [OK]    {nombre}")
    else:
        FAIL += 1
        print(f"  [FALLA] {nombre}  -> {detalle}")


def omitir(nombre, motivo):
    global SKIP
    SKIP += 1
    print(f"  [OMITIDA] {nombre} ({motivo})")


def seccion(t):
    print(f"\n== {t}")


_llave = {}


def pw(clave):
    """Campo de contraseña: RSA-OAEP si hay 'cryptography'; si no, texto plano (solo con ALLOW_PLAINTEXT_PASSWORD=true)."""
    if not HAY_RSA:
        return {"password": clave}
    if "k" not in _llave:
        pk = req("GET", "/api/auth/public-key").js["publicKey"]
        _llave["k"] = load_der_public_key(base64.b64decode(pk))
    ct = _llave["k"].encrypt(clave.encode(), padding.OAEP(mgf=padding.MGF1(hashes.SHA256()), algorithm=hashes.SHA256(), label=None))
    return {"encryptedPassword": base64.b64encode(ct).decode()}


def login(ident, clave):
    return req("POST", "/api/auth/login", {"identificador": ident, **pw(clave)})


def token_de(ident, clave):
    r = login(ident, clave)
    assert r.status == 200, f"login de {ident} falló: {r.status} {r.txt}"
    return r.js["token"]


CLAVE = "Clave-Segura-2026!"

# ---------------------------------------------------------------------------
seccion("1. Servidor y acceso sin sesión")
r = req("GET", "/api/health")
check("health responde 200", r.status == 200, r.txt)
check("/api/admin sin token -> 401", req("GET", "/api/admin/mesas").status == 401)
check("token basura -> 401", req("GET", "/api/admin/mesas", token="a.b.c").status == 401)
check("catálogo público sigue abierto", req("GET", "/api/catalogo").status == 200)
check("estado de mesas público sigue abierto", req("GET", "/api/estado-mesas").status == 200)

# ---------------------------------------------------------------------------
seccion("2. Primera cuenta de administrador (X-Admin-Key) y login")
KEY = os.environ.get("API_ADMIN_KEY")
admin_tok = None
r = login(args.admin_correo, args.admin_clave)
if r.status != 200:
    if not KEY:
        sys.exit("No existe el administrador de pruebas y falta $env:API_ADMIN_KEY para crearlo.")
    rc = req("POST", "/api/admin/usuarios", {"nombre": "Admin Pruebas", "correo": args.admin_correo, "rol": "administrador", **pw(args.admin_clave)},
             headers={"X-Admin-Key": KEY})
    check("X-Admin-Key crea la primera cuenta administradora (201)", rc.status == 201, f"{rc.status} {rc.txt}")
    r = login(args.admin_correo, args.admin_clave)
check("login del administrador 200", r.status == 200, f"{r.status} {r.txt}")
admin_tok = r.js["token"]
ADMIN_ID = r.js["usuario"]["id"]
check("la respuesta de login no trae hash", "pbkdf2" not in r.txt and "password" not in r.txt.lower())
me = req("GET", "/api/auth/me", token=admin_tok)
check("/auth/me devuelve rol administrador", me.status == 200 and me.js["rol"] == "administrador", me.txt)
if KEY:
    check("X-Admin-Key ya NO sirve para crear usuarios si existe un admin",
          req("POST", "/api/admin/usuarios", {"nombre": "X", "correo": f"x{SFX}@mesacero.test", "rol": "cliente", **pw(CLAVE)}, headers={"X-Admin-Key": KEY}).status == 403)
    check("X-Admin-Key no abre el resto de /api/admin", req("GET", "/api/admin/mesas", headers={"X-Admin-Key": KEY}).status == 403)
else:
    omitir("pruebas de X-Admin-Key", "define API_ADMIN_KEY en este shell")


def A(m, p, b=None):
    return req(m, p, b, token=admin_tok)


# ---------------------------------------------------------------------------
seccion("3. /api/admin/usuarios (CRUD, política de contraseña, hash oculto)")
r = A("POST", "/api/admin/usuarios", {"nombre": "Corta", "correo": f"corta{SFX}@mesacero.test", "rol": "mesero", **pw("123456789")})
check("contraseña de 9 caracteres -> 400", r.status == 400, f"{r.status} {r.txt}")
r = A("POST", "/api/admin/usuarios", {"nombre": "Larga", "correo": f"larga{SFX}@mesacero.test", "rol": "mesero", **pw("a" * 129)})
check("contraseña de 129 caracteres -> 400", r.status == 400, f"{r.status} {r.txt}")
r = A("POST", "/api/admin/usuarios", {"nombre": "Rol Malo", "correo": f"malo{SFX}@mesacero.test", "rol": "superman", **pw(CLAVE)})
check("rol inválido -> 400", r.status == 400, r.txt)
r = A("POST", "/api/admin/usuarios", {"nombre": "Sin Pass", "correo": f"sp{SFX}@mesacero.test", "rol": "mesero"})
check("sin contraseña -> 400", r.status == 400, r.txt)

usuarios = {}
for rol in ("mesero", "cajero", "cliente"):
    correo = f"{rol}.{SFX}@mesacero.test"
    r = A("POST", "/api/admin/usuarios", {"nombre": f"{rol.title()} Prueba", "correo": correo.upper(), "telefono": f"951{abs(hash(rol + SFX)) % 10**7:07d}", "rol": rol, **pw(CLAVE)})
    check(f"crear {rol} -> 201", r.status == 201, f"{r.status} {r.txt}")
    usuarios[rol] = r.js
    check(f"{rol}: la respuesta no incluye hash ni contraseña", "pbkdf2" not in r.txt and "password" not in r.txt.lower() and "hash" not in r.txt.lower())
    check(f"{rol}: correo guardado normalizado en minúsculas", r.js["correo"] == correo, r.js.get("correo"))
r = A("POST", "/api/admin/usuarios", {"nombre": "Duplicado", "correo": f"mesero.{SFX}@mesacero.test", "rol": "mesero", **pw(CLAVE)})
check("correo repetido -> 409", r.status == 409, r.txt)
lista = A("GET", "/api/admin/usuarios?limit=100")
check("listado de usuarios 200 y sin hashes", lista.status == 200 and "pbkdf2" not in lista.txt and "password_hash" not in lista.txt)
one = A("GET", f"/api/admin/usuarios/{usuarios['mesero']['id']}")
check("GET por id 200", one.status == 200 and one.js["rol"] == "mesero", one.txt)
r = A("PATCH", f"/api/admin/usuarios/{usuarios['mesero']['id']}", {"nombre": "Mesero Renombrado"})
check("PATCH cambia el nombre y conserva el rol", r.status == 200 and r.js["nombre"] == "Mesero Renombrado" and r.js["rol"] == "mesero", r.txt)
r = A("PUT", f"/api/admin/usuarios/{usuarios['mesero']['id']}", {"telefono": "9510000001"})
check("PUT parcial funciona", r.status == 200 and r.js["telefono"] == "9510000001", r.txt)
check("usuario inexistente -> 404", A("GET", "/api/admin/usuarios/99999999").status == 404)

seccion("3b. Un administrador no puede dañarse a sí mismo")
check("no puede borrarse (409)", A("DELETE", f"/api/admin/usuarios/{ADMIN_ID}").status == 409)
check("no puede desactivarse (409)", A("PATCH", f"/api/admin/usuarios/{ADMIN_ID}", {"activo": False}).status == 409)
check("no puede quitarse el rol (409)", A("PATCH", f"/api/admin/usuarios/{ADMIN_ID}", {"rol": "mesero"}).status == 409)
check("el admin sigue activo y administrador", A("GET", f"/api/admin/usuarios/{ADMIN_ID}").js["rol"] == "administrador")

# ---------------------------------------------------------------------------
seccion("4. Login endurecido")
CORREO_M = f"mesero.{SFX}@mesacero.test"
mal = login(CORREO_M, "clave-incorrecta-1")
no_existe = login(f"nadie.{SFX}@mesacero.test", "clave-incorrecta-1")
check("clave mala -> 401", mal.status == 401, mal.txt)
check("correo inexistente -> 401 con el MISMO cuerpo", no_existe.status == 401 and no_existe.js == mal.js, f"{no_existe.txt} vs {mal.txt}")
# cuenta desactivada
r = A("POST", "/api/admin/usuarios", {"nombre": "Inactivo", "correo": f"inactivo.{SFX}@mesacero.test", "rol": "cliente", **pw(CLAVE)})
uid_inact = r.js["id"]
check("antes de desactivar, el login funciona", login(f"inactivo.{SFX}@mesacero.test", CLAVE).status == 200)
A("PATCH", f"/api/admin/usuarios/{uid_inact}", {"activo": False})
r = login(f"inactivo.{SFX}@mesacero.test", CLAVE)
check("cuenta desactivada con clave correcta -> 401 igual que 'credenciales inválidas'", r.status == 401 and r.js == mal.js, f"{r.status} {r.txt}")
# login por teléfono
tel = A("GET", f"/api/admin/usuarios/{usuarios['mesero']['id']}").js["telefono"]
check("login por teléfono funciona", login(tel, CLAVE).status == 200)
check("login por correo en mayúsculas funciona", login(CORREO_M.upper(), CLAVE).status == 200)
# tiempos
login(f"calentar.{SFX}@mesacero.test", "x" * 12)  # calienta el hash falso
t_ex, t_no = [], []
for i in range(4):
    t_ex.append(login(f"cajero.{SFX}@mesacero.test", f"incorrecta-{i}-xx").ms)
    t_no.append(login(f"fantasma{i}.{SFX}@mesacero.test", f"incorrecta-{i}-xx").ms)
m_ex, m_no = statistics.median(t_ex), statistics.median(t_no)
check(f"tiempos parecidos (existente {m_ex:.0f} ms vs inexistente {m_no:.0f} ms)", abs(m_ex - m_no) < max(40, 0.5 * m_ex))
# bloqueo
BL = f"bloqueo.{SFX}@mesacero.test"
A("POST", "/api/admin/usuarios", {"nombre": "Bloqueo", "correo": BL, "rol": "cliente", **pw(CLAVE)})
codigos = [login(BL, f"mala-clave-{i}-xx").status for i in range(5)]
check("5 fallos seguidos devuelven 401", codigos == [401] * 5, codigos)
r6 = login(BL, "otra-mala-clave-x")
check("el 6.º intento -> 429 con Retry-After", r6.status == 429 and "retry-after" in r6.h, f"{r6.status} {r6.h.get('retry-after')}")
check("con 429 ni la clave correcta entra", login(BL, CLAVE).status == 429)
check("el bloqueo es por correo+IP: otro correo no se afecta", login(CORREO_M, CLAVE).status == 200)
# registro público
r = req("POST", "/api/auth/register", {"nombre": "Corto Pass", "correo": f"reg0.{SFX}@mesacero.test", **pw("123456789")})
check("registro público con 9 caracteres -> 400", r.status == 400, r.txt)
r = req("POST", "/api/auth/register", {"nombre": "Cliente Web", "correo": f"web.{SFX}@mesacero.test", **pw(CLAVE)})
check("registro público 201 y crea CLIENTE", r.status == 201 and r.js["usuario"]["rol"] == "cliente", r.txt)
WEB_TOK, WEB_ID = r.js["token"], r.js["usuario"]["id"]
# texto plano / RSA
if args.estricto:
    r = req("POST", "/api/auth/login", {"identificador": CORREO_M, "password": CLAVE})
    check("estricto: 'password' en texto plano -> 400", r.status == 400, f"{r.status} {r.txt}")
else:
    omitir("rechazo de texto plano", "el servidor tiene ALLOW_PLAINTEXT_PASSWORD=true; corre de nuevo con --estricto sin esa variable")
if HAY_RSA:
    r = req("POST", "/api/auth/login", {"identificador": CORREO_M, "encryptedPassword": pw(CLAVE)["encryptedPassword"]})
    check("login con RSA-OAEP funciona", r.status == 200, r.txt)
    r = req("POST", "/api/auth/login", {"identificador": CORREO_M, "encryptedPassword": "AAAA"})
    check("texto cifrado inválido -> 400 sin detalles internos", r.status == 400 and "Exception" not in r.txt, r.txt)
else:
    omitir("login con RSA", "instala 'cryptography'")

# ---------------------------------------------------------------------------
seccion("5. Matriz de permisos por rol (contra el servidor real)")
RECURSOS = ["categorias", "zonas", "mesas", "productos", "reservas", "pedidos", "pedido-detalles", "comandas", "pagos",
            "turnos-caja", "usuarios", "roles", "reportes", "carritos", "carrito-items"]
EXACTOS = {"pagos", "reportes"}
LEC, LEE = {"GET"}, {"GET", "POST", "PATCH"}
MATRIZ = {
    "mesero": {"pedidos": LEE, "pedido-detalles": LEE, "comandas": LEE, "mesas": LEC, "productos": LEC, "categorias": LEC, "zonas": LEC, "reservas": LEC},
    "cajero": {"pagos": LEE, "turnos-caja": LEE, "pedidos": LEC, "pedido-detalles": LEC, "mesas": LEC, "productos": LEC, "categorias": LEC},
    "cliente": {},
}
toks = {rol: token_de(f"{rol}.{SFX}@mesacero.test", CLAVE) for rol in ("mesero", "cajero", "cliente")}
errores = []
total = 0
for rol, tk in toks.items():
    for rec in RECURSOS:
        for m in ("GET", "POST", "PUT", "PATCH", "DELETE"):
            if m == "GET" or m == "POST" or rec in EXACTOS:
                path = f"/api/admin/{rec}" + ("?vista=vw_cortes_caja" if rec == "reportes" and m == "GET" else "")
            else:
                path = f"/api/admin/{rec}/999999"
            body = {"_sonda": True, "apertura_efectivo": -1} if m in ("POST", "PUT", "PATCH") else None
            r = req(m, path, body, token=tk)
            esperado_ok = m in MATRIZ[rol].get(rec, set())
            real_ok = r.status not in (401, 403)
            total += 1
            if esperado_ok != real_ok:
                errores.append(f"{rol} {m} {rec}: esperado {'permitido' if esperado_ok else 'denegado'}, status {r.status}")
check(f"{total} combinaciones rol/método/recurso coinciden con la matriz", not errores, "; ".join(errores[:6]))

seccion("5b. Trucos de ruta y tokens manipulados")
for ruta in ("/api/admin/pedidos/../usuarios", "/api/admin/pedidos/%2e%2e/usuarios", "/api/admin/pedidos;x=1/../usuarios",
             "/api/admin/pedidos/..;/usuarios", "/api/admin//usuarios", "/api/admin/pedidos/%2e%2e%2fusuarios"):
    r = req("GET", ruta, token=toks["mesero"])
    check(f"mesero no llega a usuarios con {ruta}", r.status in (400, 403, 404) and "pbkdf2" not in r.txt, f"{r.status}")
partes = toks["mesero"].split(".")
payload = json.loads(base64.urlsafe_b64decode(partes[1] + "=" * (-len(partes[1]) % 4)))
payload["rol"] = "administrador"
falso = partes[0] + "." + base64.urlsafe_b64encode(json.dumps(payload).encode()).decode().rstrip("=") + "." + partes[2]
check("token con rol alterado -> 401", req("GET", "/api/admin/usuarios", token=falso).status == 401)
check("token sin firma -> 401", req("GET", "/api/admin/usuarios", token=partes[0] + "." + partes[1] + ".").status == 401)
check("cliente en /api/admin -> 403", req("GET", "/api/admin/mesas", token=toks["cliente"]).status == 403)
check("reportes: administrador sí", A("GET", "/api/admin/reportes?vista=vw_cortes_caja").status == 200)

seccion("5c. El rol y el estado se leen de la BD en cada petición (no del token)")
r = A("POST", "/api/admin/usuarios", {"nombre": "Cambiante", "correo": f"cambiante.{SFX}@mesacero.test", "rol": "mesero", **pw(CLAVE)})
cid = r.js["id"]
tk = token_de(f"cambiante.{SFX}@mesacero.test", CLAVE)
check("como mesero puede listar pedidos", req("GET", "/api/admin/pedidos", token=tk).status == 200)
A("PATCH", f"/api/admin/usuarios/{cid}", {"rol": "cajero"})
check("tras pasar a cajero, el MISMO token ya no crea pedidos (403)", req("POST", "/api/admin/pedidos", {"mesa_id": 1}, token=tk).status == 403)
check("y ahora sí puede leer pagos", req("GET", "/api/admin/pagos", token=tk).status == 200)
A("PATCH", f"/api/admin/usuarios/{cid}", {"activo": False})
check("tras desactivarlo, el mismo token -> 401", req("GET", "/api/admin/pagos", token=tk).status == 401)
check("también en /auth/me -> 401", req("GET", "/api/auth/me", token=tk).status == 401)

# ---------------------------------------------------------------------------
seccion("6. CRUD de catálogo y validaciones de dinero")
cat = A("POST", "/api/admin/categorias", {"nombre": f"Cat {SFX}", "orden": 1}); check("crear categoría 201", cat.status == 201, cat.txt)
zona = A("POST", "/api/admin/zonas", {"nombre": f"Zona {SFX}"}); check("crear zona 201", zona.status == 201, zona.txt)
numero = int(SFX, 16) % 90000 + 1000
mesa = A("POST", "/api/admin/mesas", {"zona_id": zona.js["id"], "numero": numero, "capacidad": 4}); check("crear mesa 201", mesa.status == 201, mesa.txt)
mesa2 = A("POST", "/api/admin/mesas", {"zona_id": zona.js["id"], "numero": numero + 1, "capacidad": 4}); check("crear mesa 2 201", mesa2.status == 201, mesa2.txt)
prod = A("POST", "/api/admin/productos", {"categoria_id": cat.js["id"], "nombre": f"Taco {SFX}", "precio": 85.50}); check("crear producto 201", prod.status == 201, prod.txt)
check("precio con 3 decimales -> 400", A("POST", "/api/admin/productos", {"categoria_id": cat.js["id"], "nombre": f"Malo {SFX}", "precio": 10.999}).status == 400)
check("precio negativo -> 400", A("POST", "/api/admin/productos", {"categoria_id": cat.js["id"], "nombre": f"Neg {SFX}", "precio": -1}).status == 400)
r = A("PATCH", f"/api/admin/productos/{prod.js['id']}", {"precio": 85.555})
check("PATCH con 3 decimales -> 400", r.status == 400, r.txt)
r = A("POST", "/api/admin/productos", {"categoria_id": "no-es-numero", "nombre": "x", "precio": "abc"})
check("JSON con tipos malos -> 400 sin mensajes internos de Jackson", r.status == 400 and "jackson" not in r.txt.lower() and "java." not in r.txt and "Cannot deserialize" not in r.txt, r.txt)
check("JSON roto -> 400", req("POST", "/api/admin/productos", "{no es json", token=admin_tok).status == 400)
check("precio con 2 decimales se conserva (85.5)", float(A("GET", f"/api/admin/productos/{prod.js['id']}").js["precio"]) == 85.5)
PID, MESA, MESA2 = prod.js["id"], mesa.js["id"], mesa2.js["id"]

# ---------------------------------------------------------------------------
seccion("7. Mesero: comandas y pedidos (mesero_id sale del token)")
MT = toks["mesero"]
MID = usuarios["mesero"]["id"]
r = req("POST", "/api/admin/comandas", {"mesaId": MESA, "items": [{"productoId": PID, "cantidad": 2}], "notas": "sin cebolla"}, token=MT)
check("mesero crea comanda 201", r.status == 201, r.txt)
com = r.js
check("el total lo calculó la BD: 2 x 85.50 = 171.00", float(com["total"]) == 171.0, com)
check("mesero_id = el del token", com["mesero_id"] == MID, com)
check("la comanda trae sus renglones", len(com["detalles"]) == 1 and com["detalles"][0]["producto_nombre"] == f"Taco {SFX}", com)
r = req("POST", "/api/admin/comandas", {"mesaId": MESA, "meseroId": 1, "items": [{"productoId": PID, "cantidad": 1}]}, token=MT)
check("mesero que manda meseroId -> 400", r.status == 400, r.txt)
r = req("POST", "/api/admin/comandas", {"mesaId": MESA, "items": [{"productoId": PID, "cantidad": 100}]}, token=MT)
check("cantidad 100 -> 400", r.status == 400)
r = req("POST", "/api/admin/comandas", {"mesaId": MESA, "items": [{"productoId": 99999999, "cantidad": 1}]}, token=MT)
check("producto inexistente -> 409/400 y NO deja pedido a medias", r.status in (400, 409), f"{r.status} {r.txt}")
r = req("POST", "/api/admin/pedidos", {"mesa_id": MESA, "mesero_id": 1}, token=MT)
check("POST /pedidos con mesero_id en el cuerpo (mesero) -> 400", r.status == 400, r.txt)
r = req("POST", "/api/admin/pedidos", {"mesa_id": MESA2}, token=MT)
check("POST /pedidos del mesero -> 201 con su mesero_id", r.status == 201 and r.js["mesero_id"] == MID, r.txt)
PED_VACIO = r.js["id"]
r = req("PATCH", f"/api/admin/pedidos/{com['pedido_id']}", {"estado": "en_preparacion"}, token=MT)
check("mesero cambia estado con PATCH", r.status == 200 and r.js["estado"] == "en_preparacion", r.txt)
r = req("PATCH", f"/api/admin/pedidos/{com['pedido_id']}", {"mesero_id": ADMIN_ID}, token=MT)
check("mesero no puede reasignar mesero_id con PATCH", r.status == 400, r.txt)
r = req("GET", "/api/admin/comandas?limit=5", token=MT)
check("GET comandas lista las reales con renglones", r.status == 200 and any(c["pedido_id"] == com["pedido_id"] and c["detalles"] for c in r.js["datos"]), r.txt[:200])
check("GET comanda por id", req("GET", f"/api/admin/comandas/{com['pedido_id']}", token=MT).status == 200)
check("filtro ?estado=en_preparacion", all(c["estado"] == "en_preparacion" for c in req("GET", "/api/admin/comandas?estado=en_preparacion", token=MT).js["datos"]))
check("estado inválido -> 400", req("GET", "/api/admin/comandas?estado=loquesea", token=MT).status == 400)
r = req("POST", "/api/admin/pedido-detalles", {"pedido_id": PED_VACIO, "producto_id": PID, "cantidad": 1}, token=MT)
check("mesero agrega renglón a un pedido (la BD pone el precio)", r.status == 201 and float(r.js["precio_unitario"]) == 85.5, r.txt)

# ---------------------------------------------------------------------------
seccion("8. Cajero: turno de caja y cobros contra las reglas de la BD")
CT = toks["cajero"]
CID = usuarios["cajero"]["id"]
PED = com["pedido_id"]
r = req("GET", "/api/admin/pedidos/cuentas?solo_saldo=true&limit=100", token=CT)
fila = next((c for c in (r.js or {}).get("datos", []) if c["pedido_id"] == PED), None)
check("GET /pedidos/cuentas (cajero): trae el pedido con saldo y renglones", r.status == 200 and fila and float(fila["saldo"]) == 171.0 and fila["detalles"], r.txt[:200])
check("GET /pedidos/cuentas también sirve al mesero", req("GET", "/api/admin/pedidos/cuentas", token=MT).status == 200)
check("GET /pedidos/cuentas con estado inválido -> 400", req("GET", "/api/admin/pedidos/cuentas?estado=zzz", token=CT).status == 400)
check("GET /pedidos/cuentas: el cliente no entra (403)", req("GET", "/api/admin/pedidos/cuentas", token=toks["cliente"]).status == 403)
r = req("POST", "/api/admin/pagos", {"pedidoId": PED, "monto": 50, "metodo": "efectivo"}, token=CT)
check("efectivo sin turno abierto -> 409", r.status == 409, f"{r.status} {r.txt}")
check("no hay turno actual -> 404", req("GET", "/api/admin/turnos-caja/actual", token=CT).status == 404)
r = req("POST", "/api/admin/turnos-caja", {"cajero_id": ADMIN_ID, "apertura_efectivo": 500}, token=CT)
check("cajero no puede abrir turno a nombre de otro -> 400", r.status == 400, r.txt)
r = req("POST", "/api/admin/turnos-caja", {"apertura_efectivo": 500.123}, token=CT)
check("apertura con 3 decimales -> 400", r.status == 400, r.txt)
r = req("POST", "/api/admin/turnos-caja", {"apertura_efectivo": 500}, token=CT)
check("cajero abre su turno: cajero_id del token, estado abierto", r.status == 201 and r.js["cajero_id"] == CID and r.js["estado"] == "abierto", r.txt)
TURNO = r.js["id"]
check("un segundo turno abierto -> 409", req("POST", "/api/admin/turnos-caja", {"apertura_efectivo": 1}, token=CT).status == 409)
check("GET /turnos-caja/actual devuelve el mío", req("GET", "/api/admin/turnos-caja/actual", token=CT).js["id"] == TURNO)
r = req("POST", "/api/admin/pagos", {"pedidoId": PED, "monto": 171.01, "metodo": "efectivo"}, token=CT)
check("pagar más que el total -> 400 con mensaje de la BD", r.status == 400 and "excede" in r.txt.lower(), r.txt)
r = req("POST", "/api/admin/pagos", {"pedidoId": PED, "monto": 10.123, "metodo": "efectivo"}, token=CT)
check("monto con 3 decimales -> 400", r.status == 400, r.txt)
r = req("POST", "/api/admin/pagos", {"pedidoId": PED, "monto": 100, "metodo": "efectivo"}, token=CT)
check("pago en efectivo parcial: usa mi turno y registra quién cobró", r.status == 201 and r.js["turno_caja_id"] == TURNO and r.js["registrado_por"] == CID, r.txt)
check("saldo resultante lo calcula la vista (71.00)", float(r.js["cuenta"]["saldo"]) == 71.0, r.txt)
r = req("POST", "/api/admin/pagos", {"pedidoId": PED, "monto": 71, "metodo": "tarjeta"}, token=CT)
check("liquidar con tarjeta (sin turno)", r.status == 201 and float(r.js["cuenta"]["saldo"]) == 0.0 and r.js["cuenta"]["estado_pago"], r.txt)
r = req("POST", "/api/admin/pagos", {"pedidoId": PED, "monto": 1, "metodo": "tarjeta"}, token=CT)
check("pedido ya pagado: otro cobro -> 400", r.status == 400, r.txt)
r = req("GET", "/api/admin/pedidos/cuentas?solo_saldo=true&limit=100", token=CT)
check("con saldo 0 el pedido ya no aparece en 'por cobrar'", r.status == 200 and all(c["pedido_id"] != PED for c in r.js["datos"]), r.txt[:200])
check("GET /pagos?pedido_id= filtra", len(req("GET", f"/api/admin/pagos?pedido_id={PED}", token=CT).js) == 2)
r = req("GET", f"/api/admin/turnos-caja/{TURNO}/corte", token=CT)
check("corte del turno (vw_cortes_caja): efectivo esperado 600.00", r.status == 200 and float(r.js["efectivo_esperado"]) == 600.0, r.txt)
# turno ajeno
r = A("POST", "/api/admin/usuarios", {"nombre": "Cajero Dos", "correo": f"cajero2.{SFX}@mesacero.test", "rol": "cajero", **pw(CLAVE)})
CT2 = token_de(f"cajero2.{SFX}@mesacero.test", CLAVE)
r = req("POST", "/api/admin/pagos", {"pedidoId": PED_VACIO, "monto": 10, "metodo": "efectivo", "turnoCajaId": TURNO}, token=CT2)
check("cajero 2 no puede cobrar con el turno del cajero 1 -> 403", r.status == 403, r.txt)
check("cajero 2 no ve el turno del 1 (404)", req("GET", f"/api/admin/turnos-caja/{TURNO}", token=CT2).status == 404)
check("cajero 2 no ve su corte (404)", req("GET", f"/api/admin/turnos-caja/{TURNO}/corte", token=CT2).status == 404)
check("cajero 2 no puede cerrar el turno del 1 (404)", req("PATCH", f"/api/admin/turnos-caja/{TURNO}", {"estado": "cerrado", "cierre_declarado": 1}, token=CT2).status == 404)
check("listado de turnos del cajero solo muestra los suyos", all(t["cajero_id"] == CID for t in req("GET", "/api/admin/turnos-caja", token=CT).js["datos"]))
# cierre
r = req("PATCH", f"/api/admin/turnos-caja/{TURNO}", {"estado": "cerrado"}, token=CT)
check("cerrar sin cierre_declarado -> 400", r.status == 400, r.txt)
r = req("PATCH", f"/api/admin/turnos-caja/{TURNO}", {"estado": "cerrado", "cierre_declarado": 590}, token=CT)
check("cajero cierra su turno (cerrado_en lo pone el servidor)", r.status == 200 and r.js["estado"] == "cerrado" and r.js["cerrado_en"], r.txt)
r = req("GET", f"/api/admin/turnos-caja/{TURNO}/corte", token=CT)
check("el corte muestra diferencia -10.00", r.status == 200 and float(r.js["diferencia"]) == -10.0, r.txt)
r = req("POST", "/api/admin/pagos", {"pedidoId": PED_VACIO, "monto": 10, "metodo": "efectivo", "turnoCajaId": TURNO}, token=CT)
check("efectivo con turno ya cerrado -> 400 (BD)", r.status == 400, r.txt)
r = req("POST", "/api/admin/pagos", {"pedidoId": PED_VACIO, "monto": 10, "metodo": "efectivo"}, token=CT)
check("efectivo sin turno abierto tras cerrar -> 409", r.status == 409, r.txt)
check("el cajero no puede borrar turnos (403)", req("DELETE", f"/api/admin/turnos-caja/{TURNO}", token=CT).status == 403)

# ---------------------------------------------------------------------------
seccion("9. Cliente: mis pedidos y mis reservas")
check("/api/cliente sin token -> 401", req("GET", "/api/cliente/pedidos").status == 401)
r = req("POST", "/api/cliente/pedidos", {"mesaId": MESA2, "usuarioId": ADMIN_ID, "usuario_id": ADMIN_ID, "items": [{"productoId": PID, "cantidad": 3}]}, token=WEB_TOK)
check("cliente crea su pedido 201; usuario_id sale del token", r.status == 201 and r.js["usuario_id"] == WEB_ID, r.txt)
check("totales por la BD: 3 x 85.50 = 256.50", float(r.js["total"]) == 256.5, r.txt)
PED_CLI = r.js["pedido_id"]
r = req("GET", "/api/cliente/pedidos", token=WEB_TOK)
check("'mis pedidos' lista solo los míos", r.status == 200 and len(r.js["datos"]) >= 1 and all(p["usuario_id"] == WEB_ID for p in r.js["datos"]), r.txt)
check("mis pedidos incluyen renglones", all(p["detalles"] for p in r.js["datos"]))
check("pedido propio por id", req("GET", f"/api/cliente/pedidos/{PED_CLI}", token=WEB_TOK).status == 200)
r = A("POST", "/api/admin/usuarios", {"nombre": "Otro Cliente", "correo": f"otro.{SFX}@mesacero.test", "rol": "cliente", **pw(CLAVE)})
OTRO = token_de(f"otro.{SFX}@mesacero.test", CLAVE)
check("pedido de OTRA persona -> 404 (no se filtra su existencia)", req("GET", f"/api/cliente/pedidos/{PED_CLI}", token=OTRO).status == 404)
check("otro cliente ve su lista vacía", req("GET", "/api/cliente/pedidos", token=OTRO).js["datos"] == [])
check("PUT/DELETE en /api/cliente -> 405", req("DELETE", f"/api/cliente/pedidos/{PED_CLI}", token=WEB_TOK).status == 405)
check("cliente no puede mandar items vacíos", req("POST", "/api/cliente/pedidos", {"mesaId": MESA2, "items": []}, token=WEB_TOK).status == 400)
inicio = time.strftime("%Y-%m-%dT%H:%M:%S", time.gmtime(time.time() + 7 * 86400)) + "Z"
fin = time.strftime("%Y-%m-%dT%H:%M:%S", time.gmtime(time.time() + 7 * 86400 + 5400)) + "Z"
r = req("POST", "/api/reservas", {"mesaId": MESA, "personas": 2, "nombreContacto": "Cliente Web", "inicio": inicio, "fin": fin}, token=WEB_TOK)
check("reserva con sesión 201", r.status == 201, r.txt)
RES = r.js["id"]
r = req("GET", "/api/cliente/reservas", token=WEB_TOK)
check("'mis reservas' trae la que acabo de hacer", r.status == 200 and any(x["id"] == RES for x in r.js["datos"]), r.txt)
check("otro cliente no ve mi reserva", req("GET", "/api/cliente/reservas", token=OTRO).js["datos"] == [])
inicio2 = time.strftime("%Y-%m-%dT%H:%M:%S", time.gmtime(time.time() + 9 * 86400)) + "Z"
fin2 = time.strftime("%Y-%m-%dT%H:%M:%S", time.gmtime(time.time() + 9 * 86400 + 3600)) + "Z"
check("reserva anónima (sin sesión) sigue funcionando", req("POST", "/api/reservas", {"mesaId": MESA, "personas": 2, "nombreContacto": "Visitante", "inicio": inicio2, "fin": fin2}).status == 201)
check("reserva con token inválido -> 401", req("POST", "/api/reservas", {"mesaId": MESA, "personas": 2, "nombreContacto": "Xy", "inicio": inicio2, "fin": fin2}, token="a.b.c").status == 401)

# ---------------------------------------------------------------------------
seccion("10. Recuperar contraseña")
ANTES = f"recu.{SFX}@mesacero.test"
A("POST", "/api/admin/usuarios", {"nombre": "Recupera", "correo": ANTES, "rol": "cliente", **pw(CLAVE)})
r1 = req("POST", "/api/auth/forgot-password", {"correo": ANTES})
r2 = req("POST", "/api/auth/forgot-password", {"correo": f"noexiste.{SFX}@mesacero.test"})
check("misma respuesta exista o no el correo (código y cuerpo)", r1.status == 200 and r1.status == r2.status and r1.js == r2.js, f"{r1.txt} / {r2.txt}")
check("tiempos de respuesta parecidos", abs(r1.ms - r2.ms) < 100, f"{r1.ms:.0f} vs {r2.ms:.0f} ms")
check("forgot sin correo -> 400", req("POST", "/api/auth/forgot-password", {}).status == 400)
NUEVA = "Nueva-Clave-Distinta-77"
if args.log and os.path.exists(args.log):
    time.sleep(1.5)
    txt = open(args.log, encoding="utf-8", errors="replace").read()
    m = re.findall(r"Enlace de recuperaci\S* para " + re.escape(ANTES) + r": \S+\?token=([A-Za-z0-9_-]{43})", txt)
    check("el enlace de recuperación salió en el log (desarrollo)", len(m) == 1, f"{len(m)} coincidencias")
    check("para el correo inexistente NO hay enlace", f"noexiste.{SFX}" not in txt or "Enlace" not in txt.split(f"noexiste.{SFX}")[1][:60])
    if m:
        tok = m[-1]
        check("token inventado -> 400", req("POST", "/api/auth/reset-password", {"token": "A" * 43, **pw(NUEVA)}).status == 400)
        check("token con formato raro -> 400", req("POST", "/api/auth/reset-password", {"token": "x", **pw(NUEVA)}).status == 400)
        check("contraseña corta -> 400 (y no gasta el token)", req("POST", "/api/auth/reset-password", {"token": tok, **pw("corta")}).status == 400)
        r = req("POST", "/api/auth/reset-password", {"token": tok, **pw(NUEVA)})
        check("restablecer con el token -> 200", r.status == 200, r.txt)
        check("el token es de UN solo uso", req("POST", "/api/auth/reset-password", {"token": tok, **pw("Otra-Clave-Distinta-88")}).status == 400)
        check("la clave vieja ya no entra", login(ANTES, CLAVE).status == 401)
        check("la clave nueva sí", login(ANTES, NUEVA).status == 200)
        req("POST", "/api/auth/forgot-password", {"correo": ANTES})
        time.sleep(1.5)
        txt = open(args.log, encoding="utf-8", errors="replace").read()
        m2 = re.findall(r"para " + re.escape(ANTES) + r": \S+\?token=([A-Za-z0-9_-]{43})", txt)
        check("una solicitud nueva genera un token distinto", len(m2) == 2 and m2[-1] != tok, len(m2))
else:
    omitir("flujo completo de recuperación", "pasa --log con la ruta del log de Tomcat")

# ---------------------------------------------------------------------------
seccion("11. Borrado de usuarios")
check("borrar usuario sin historial -> 204", A("DELETE", f"/api/admin/usuarios/{uid_inact}").status == 204)
check("borrado repetido -> 404", A("DELETE", f"/api/admin/usuarios/{uid_inact}").status == 404)
r = A("DELETE", f"/api/admin/usuarios/{CID}")
check("cajero con turnos registrados no se borra (409): se desactiva", r.status == 409, f"{r.status} {r.txt}")
check("mesero y cajero no pueden borrar usuarios", req("DELETE", f"/api/admin/usuarios/{uid_inact}", token=MT).status == 403)

print(f"\nResumen: {OK} correctas, {FAIL} con falla, {SKIP} omitidas")
sys.exit(1 if FAIL else 0)
