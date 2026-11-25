# MesaCero - Backend

Sistema de gestión de restaurantes desarrollado como proyecto
académico colaborativo, encargado de administrar los productos,
usuarios, mesas, reservas, pedidos y pagos del restaurante.

Este repositorio contiene la lógica del negocio, la API REST
y los scripts de la base de datos PostgreSQL.

## Tecnologías utilizadas

- Java
- Jakarta Servlets 6
- Apache Maven
- Eclipse Jetty 12
- PostgreSQL
- HikariCP
- Jackson
- JDBC
- JWT
- RSA y PBKDF2

## Requisitos

- Java JDK 17 o 21
- Maven 3.9 o superior
- PostgreSQL 15 o superior
- Git
- Visual Studio Code (recomendado)

No es necesario instalar Tomcat o GlassFish para ejecutar
el proyecto mediante Jetty.

## Instalación

Clonar el repositorio:

```powershell
git clone https://github.com/Jahean-s/MesaCero-Backend.git
cd MesaCero-Backend
```

## Configuración de PostgreSQL

Comprobar que PostgreSQL esté funcionando:

```powershell
pg_isready
```

### Configurar la codificación UTF-8

Antes de importar los archivos SQL, ejecutar:

```powershell
chcp 65001
$env:PGCLIENTENCODING = "UTF8"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
```

Esta configuración evita que los caracteres especiales,
acentos y la letra ñ se almacenen incorrectamente.

### Crear la base de datos

```powershell
psql -U postgres -c "CREATE DATABASE mesa_cero;"
```

Si la base de datos ya existe y está inicializada, no es
necesario crearla nuevamente ni volver a importar los scripts.

### Importar los archivos SQL

Ejecutar los siguientes comandos en orden:

```powershell
psql -U postgres -d mesa_cero -v ON_ERROR_STOP=1 -f database/01_esquema.sql
psql -U postgres -d mesa_cero -v ON_ERROR_STOP=1 -f database/02_funciones_triggers.sql
psql -U postgres -d mesa_cero -v ON_ERROR_STOP=1 -f database/03_vistas.sql
psql -U postgres -d mesa_cero -v ON_ERROR_STOP=1 -f database/04_datos_demo.sql
```

Si algún comando presenta un error, detener la instalación
y revisar el problema antes de ejecutar el siguiente.

### Verificar las tablas

```powershell
psql -U postgres -d mesa_cero -c "\dt mesacero.*"
```

El esquema debe contener 16 tablas.

## Variables de entorno

Configurar las siguientes variables en PowerShell:

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/mesa_cero"
$env:DB_USER = "postgres"
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new("", (Read-Host "Contraseña de PostgreSQL" -AsSecureString)).Password
$env:API_ADMIN_KEY = [guid]::NewGuid().ToString("N")
$env:API_TOKEN_SECRET = [guid]::NewGuid().ToString("N") + [guid]::NewGuid().ToString("N")
$env:CORS_ORIGINS = "http://localhost:4200"
```

Estas variables son temporales y deben configurarse en la
misma terminal desde la que se ejecutará el backend.

Las claves generadas son para desarrollo local.
No deben compartirse ni almacenarse en GitHub.

Si se genera una nueva clave de tokens, las sesiones
firmadas con la clave anterior dejarán de ser válidas.

## Compilación

Entrar en la carpeta del proyecto Java:

```powershell
cd backend
```

Compilar el proyecto:

```powershell
mvn clean package
```

Si la compilación es correcta, Maven mostrará:

BUILD SUCCESS

El archivo generado se encontrará en:

`backend/target/mesacero-api.war`

## Ejecución

Desde la misma terminal donde se configuraron las variables:

```powershell
mvn jetty:run
```

El servidor estará disponible en:

http://localhost:8080/mesacero-api/api

## Pruebas de funcionamiento

Abrir una segunda terminal y ejecutar:

```powershell
Invoke-RestMethod http://localhost:8080/mesacero-api/api/health
```

Consultar el catálogo de productos:

```powershell
Invoke-RestMethod http://localhost:8080/mesacero-api/api/catalogo
```

Consultar el estado de las mesas:

```powershell
Invoke-RestMethod http://localhost:8080/mesacero-api/api/estado-mesas
```

## Conexión con el frontend

- Frontend: http://localhost:4200
- Backend: http://localhost:8080
- PostgreSQL: localhost:5432
- Base de datos: mesa_cero
- Esquema: mesacero

Repositorio del frontend:

https://github.com/Jahean-s/MesaCero-Frontend

## Estructura del repositorio

- `backend/`: código fuente Java y configuración Maven.
- `database/`: scripts de PostgreSQL.
- `docs/`: documentación técnica.
- `tools/`: herramientas auxiliares.
- `README_BACKEND.md`: documentación técnica original.
- `.gitignore`: exclusión de archivos locales y compilados.

## Ramas de desarrollo

- `main`: versión principal del proyecto.
- `feature/seguridad-roles`: avances de autenticación,
  usuarios, sesiones y permisos por roles.

## Seguridad

- No subir contraseñas reales a GitHub.
- No compartir archivos .env con credenciales.
- Utilizar variables de entorno.
- Mantener las claves privadas fuera del frontend.
- Utilizar Pull Requests para integrar modificaciones.
- Reservar el usuario postgres para el desarrollo local.
- No exponer el servidor de desarrollo a Internet.

## Estado del proyecto

Se ha comprobado satisfactoriamente:

- Compilación del backend con Maven.
- Ejecución del servidor Jetty.
- Conexión con PostgreSQL.
- Creación de las 16 tablas.
- Consulta del catálogo de productos.
- Consulta del estado de las mesas.
- Comunicación entre Angular y la API REST.
- Separación del frontend y backend en repositorios independientes.

La validación integral de la autenticación, recuperación de
contraseñas y permisos por roles continúa pendiente.

La revisión de seguridad realizada durante la migración
fue preliminar y no sustituye una auditoría completa.