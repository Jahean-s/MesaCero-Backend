#!/bin/bash

set -e

export PGCLIENTENCODING=UTF8
export PGPASSWORD="${DB_PASSWORD:?Falta DB_PASSWORD}"

: "${DB_HOST:?Falta DB_HOST}"
: "${DB_USER:?Falta DB_USER}"

export DB_PORT="${DB_PORT:-5432}"
export DB_NAME="${DB_NAME:-mesa_cero}"

echo "Comprobando conexion con PostgreSQL..."

psql_db() {
    psql -h "$DB_HOST" \
         -p "$DB_PORT" \
         -U "$DB_USER" \
         -d "$DB_NAME" \
         -v ON_ERROR_STOP=1 "$@"
}

TABLAS=$(psql_db -tAc \
    "SELECT count(*) FROM information_schema.tables
     WHERE table_schema = 'mesacero'
     AND table_type = 'BASE TABLE';")

if [ "$TABLAS" = "0" ]; then

    echo "Inicializando base de datos..."

    psql_db --single-transaction \
        -f /app/database/01_esquema.sql \
        -f /app/database/02_funciones_triggers.sql \
        -f /app/database/03_vistas.sql \
        -f /app/database/04_datos_demo.sql

    echo "Base de datos inicializada correctamente."

elif [ "$TABLAS" = "16" ] || [ "$TABLAS" = "17" ]; then

    echo "La base de datos ya contiene las 16 tablas."

else

    echo "La base contiene $TABLAS tablas. Revisar instalacion."
    exit 1

fi

psql_db --single-transaction -f /app/database/06_verificacion.sql

unset PGPASSWORD

export DB_URL="jdbc:postgresql://${DB_HOST}:${DB_PORT}/${DB_NAME}"

echo "Configurando puertos de Tomcat..."

# Desactivar el puerto de apagado
sed -i 's/<Server port="8005"/<Server port="-1"/' \
    /usr/local/tomcat/conf/server.xml

# Configurar el puerto HTTP de Render
sed -i "s/port=\"8080\"/port=\"${PORT:-10000}\"/" \
    /usr/local/tomcat/conf/server.xml

echo "Iniciando servidor Java en el puerto ${PORT:-10000}..."

exec catalina.sh run