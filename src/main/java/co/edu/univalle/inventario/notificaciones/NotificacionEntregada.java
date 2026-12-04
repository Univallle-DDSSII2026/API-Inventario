package co.edu.univalle.inventario.notificaciones;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Map;

/**
 * Cuerpo del POST que Notificaciones envía al callback registrado.
 *
 * @param id identificador de la notificación (igual a {@code X-Notification-Id})
 * @param tipo tipo del catálogo, por ejemplo {@code STOCK_BAJO_INSUMO}
 * @param equipoEmisor rol que reportó el evento
 * @param equipoDestino rol que debe atenderlo
 * @param fechaRegistro cuándo se registró, en UTC ISO 8601
 * @param mensaje texto legible de máximo 200 caracteres
 * @param datos datos propios del tipo, tal como los envió el emisor
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record NotificacionEntregada(
        String id,
        String tipo,
        String equipoEmisor,
        String equipoDestino,
        String fechaRegistro,
        String mensaje,
        Map<String, Object> datos) {
}
