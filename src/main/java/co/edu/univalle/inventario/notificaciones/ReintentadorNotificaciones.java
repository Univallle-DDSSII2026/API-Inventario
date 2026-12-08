package co.edu.univalle.inventario.notificaciones;

import java.util.concurrent.TimeUnit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Tarea programada que reintenta las notificaciones de stock bajo que quedaron "Pendiente" (HU_CUTIT_17, criterio
 * 8). Revisa cada pocos segundos, y cada notificación se reintenta hasta 3 veces con 5 minutos entre intentos.
 */
@Component
public class ReintentadorNotificaciones {

    private final EnvioNotificaciones envio;

    /**
     * Crea la tarea.
     *
     * @param envio servicio que envía y reintenta las notificaciones
     */
    public ReintentadorNotificaciones(EnvioNotificaciones envio) {
        this.envio = envio;
    }

    /**
     * Reintenta las notificaciones pendientes que ya cumplieron el intervalo entre intentos.
     */
    @Scheduled(fixedDelayString = "${notificaciones.reintentos.revision-segundos:10}", timeUnit = TimeUnit.SECONDS)
    public void reintentar() {
        envio.reintentarVencidas();
    }
}
