package co.edu.univalle.inventario.notificaciones;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuración de la recepción de entregas de Notificaciones (variable NOTIFICACIONES_WEBHOOK_SECRETO).
 *
 * @param secreto secreto del callback que entrega Notificaciones al registrarlo; vacío desactiva la recepción
 * @param toleranciaSegundos antigüedad máxima aceptada de {@code X-Timestamp}, en segundos (5 minutos por contrato)
 */
@ConfigurationProperties(prefix = "notificaciones.webhook")
public record NotificacionesWebhookProperties(
        @DefaultValue("") String secreto,
        @DefaultValue("300") int toleranciaSegundos) {

    /**
     * Indica si la recepción está configurada.
     *
     * @return {@code true} si hay un secreto
     */
    public boolean activo() {
        return secreto != null && !secreto.isBlank();
    }
}
