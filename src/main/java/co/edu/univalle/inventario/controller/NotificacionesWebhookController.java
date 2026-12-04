package co.edu.univalle.inventario.controller;

import co.edu.univalle.inventario.notificaciones.RecepcionNotificaciones;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Callback donde Notificaciones entrega las notificaciones del equipo. No usa API Key: la autenticación es la firma
 * HMAC de la entrega (ver {@code ApiKeyFilter}, que deja pública esta ruta).
 */
@RestController
@RequestMapping(NotificacionesWebhookController.RUTA)
@RequiredArgsConstructor
public class NotificacionesWebhookController {

    /** Ruta pública que se registra como callback en Notificaciones. */
    public static final String RUTA = "/webhooks/notificaciones";

    private final RecepcionNotificaciones recepcion;

    /**
     * Recibe una notificación entregada por el módulo de Notificaciones.
     *
     * @param id cabecera {@code X-Notification-Id}
     * @param timestamp cabecera {@code X-Timestamp}
     * @param firma cabecera {@code X-Signature}
     * @param cuerpo cuerpo crudo de la entrega
     * @return 200 si se atendió o ya estaba atendida; un error si debe reintentarse o rechazarse
     */
    @PostMapping
    @Operation(summary = "Recibir una notificación entregada por el módulo de Notificaciones")
    @ApiResponse(responseCode = "200", description = "Entrega recibida (o repetida)")
    @ApiResponse(responseCode = "400", description = "Solicitud inválida")
    @ApiResponse(responseCode = "401", description = "Firma inválida o vencida")
    @ApiResponse(responseCode = "503", description = "Recepción no configurada")
    public ResponseEntity<Map<String, Object>> recibir(
            @RequestHeader(value = "X-Notification-Id", required = false) String id,
            @RequestHeader(value = "X-Timestamp", required = false) String timestamp,
            @RequestHeader(value = "X-Signature", required = false) String firma,
            @RequestBody(required = false) byte[] cuerpo) {
        return switch (recepcion.recibir(id, timestamp, firma, cuerpo)) {
            case ACEPTADA -> ResponseEntity.ok(Map.of("estado", "recibida"));
            case DUPLICADA -> ResponseEntity.ok(Map.of("estado", "duplicada"));
            case FIRMA_INVALIDA -> error(HttpStatus.UNAUTHORIZED, "Firma inválida o vencida");
            case SOLICITUD_INVALIDA -> error(HttpStatus.BAD_REQUEST, "Notificación inválida");
            case DESACTIVADA -> error(HttpStatus.SERVICE_UNAVAILABLE, "Recepción de notificaciones no configurada");
            case ERROR_DE_PROCESO -> error(HttpStatus.INTERNAL_SERVER_ERROR, "No se pudo procesar, reintente");
        };
    }

    private static ResponseEntity<Map<String, Object>> error(HttpStatus estado, String mensaje) {
        return ResponseEntity.status(estado).body(Map.of("codigo", estado.value(), "mensaje", mensaje));
    }
}
