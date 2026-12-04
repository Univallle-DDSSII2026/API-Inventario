package co.edu.univalle.inventario.notificaciones;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuración de la conexión con la API de Notificaciones (variables de entorno NOTIFICACIONES_URL,
 * NOTIFICACIONES_API_KEY y NOTIFICACIONES_TIMEOUT_SEGUNDOS).
 *
 * @param url dirección base de la API de Notificaciones, por ejemplo {@code https://3-147-227-180.sslip.io}
 * @param apiKey llave del rol {@code inventario}, entregada por el equipo de Notificaciones por un canal privado
 * @param timeoutSegundos tiempo máximo de espera de cada llamada
 */
@ConfigurationProperties(prefix = "notificaciones")
public record NotificacionesProperties(@DefaultValue("") String url, @DefaultValue("") String apiKey,
                                       @DefaultValue("3") int timeoutSegundos) {

    /**
     * Indica si la integración está configurada. Sin URL o sin llave no se envía nada (local y pruebas).
     *
     * @return {@code true} si hay URL y llave
     */
    public boolean activo() {
        return url != null && !url.isBlank() && apiKey != null && !apiKey.isBlank();
    }
}
