package co.edu.univalle.inventario.notificaciones;

/**
 * Resultado de un intento de envío a la API de Notificaciones.
 */
public enum ResultadoEnvio {
    /** Notificaciones respondió 200 o 201. */
    ENVIADA,
    /** La integración no está configurada (sin URL o sin llave): no se llamó a Notificaciones. */
    DESACTIVADA,
    /** Notificaciones rechazó la solicitud (401, 403, 422 u otro 4xx): es un error de configuración o de datos. */
    RECHAZADA,
    /** No se pudo completar la llamada: error de red, tiempo de espera agotado o falla 5xx. */
    FALLIDA
}
