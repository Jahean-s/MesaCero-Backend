ALTER TABLE mesacero.usuarios ADD COLUMN IF NOT EXISTS email_verificado boolean NOT NULL DEFAULT false;
ALTER TABLE mesacero.usuarios ADD COLUMN IF NOT EXISTS telefono_verificado boolean NOT NULL DEFAULT false;
ALTER TABLE mesacero.usuarios ADD COLUMN IF NOT EXISTS version_sesion integer NOT NULL DEFAULT 0;
CREATE UNIQUE INDEX IF NOT EXISTS uq_usuarios_telefono ON mesacero.usuarios(telefono) WHERE telefono IS NOT NULL AND telefono <> '';
CREATE TABLE IF NOT EXISTS mesacero.verificaciones (
 id_hash text PRIMARY KEY, destino text NOT NULL, canal text NOT NULL CHECK(canal IN ('sms','email')),
 proposito text NOT NULL CHECK(proposito IN ('registro','recuperacion')), sid text,
 creado_en timestamptz NOT NULL DEFAULT now(), expira_en timestamptz NOT NULL DEFAULT now()+interval '10 minutes',
 intentos integer NOT NULL DEFAULT 0, verificado boolean NOT NULL DEFAULT false, consumido boolean NOT NULL DEFAULT false
);
CREATE INDEX IF NOT EXISTS idx_verificaciones_destino_fecha ON mesacero.verificaciones(destino,creado_en);
CREATE INDEX IF NOT EXISTS idx_verificaciones_fecha ON mesacero.verificaciones(creado_en);

-- El correo es contacto opcional: la identidad y recuperación se verifican por SMS.
ALTER TABLE mesacero.usuarios ALTER COLUMN correo DROP NOT NULL;
