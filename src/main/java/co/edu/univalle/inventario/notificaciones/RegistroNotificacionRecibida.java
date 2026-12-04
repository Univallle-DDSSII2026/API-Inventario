package co.edu.univalle.inventario.notificaciones;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** Manejador por defecto: solo deja constancia en el log de cada notificación recibida. */
@Slf4j
@Component
public class RegistroNotificacionRecibida implements ManejadorNotificacion {

    @Override
    public void manejar(NotificacionEntregada notificacion) {
        log.info("Notificación recibida {} de tipo {} (emisor {}, destino {}): {}", notificacion.id(),
                notificacion.tipo(), notificacion.equipoEmisor(), notificacion.equipoDestino(),
                notificacion.mensaje());
    }
}
