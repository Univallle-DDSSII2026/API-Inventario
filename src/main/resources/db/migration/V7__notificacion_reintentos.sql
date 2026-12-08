-- HU_CUTIT_17: la tabla notificacion (V1) guarda cada aviso de stock bajo. Se agregan el número de intentos de envío
-- y el cuerpo exacto que se envía a Notificaciones, para reintentar siempre con los datos que tenía la salida.
ALTER TABLE notificacion ADD COLUMN intentos INTEGER NOT NULL DEFAULT 0;
ALTER TABLE notificacion ADD COLUMN cuerpo_envio TEXT NOT NULL DEFAULT '';

-- Los reintentos buscan las notificaciones "Pendiente" cuyo último intento ya cumplió el intervalo.
CREATE INDEX ix_notificacion_estado_intento ON notificacion (estado, fecha_ultimo_intento);
