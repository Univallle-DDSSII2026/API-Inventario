package co.edu.univalle.inventario.notificaciones;

import co.edu.univalle.inventario.model.Notificacion;
import co.edu.univalle.inventario.repository.NotificacionRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Envía las notificaciones de stock bajo a la API de Notificaciones y lleva su estado (HU_CUTIT_17, criterios 7 a
 * 10): "Enviada" si Notificaciones confirma, "Pendiente" mientras reintenta y "No enviada" si fallan el primer
 * envío y los 3 reintentos, uno cada 5 minutos. El envío no se hace dentro de una transacción de base de datos, así
 * que una respuesta lenta de Notificaciones no retiene conexiones ni afecta la salida ya registrada.
 */
@Service
public class EnvioNotificaciones {

    private static final Logger LOG = LoggerFactory.getLogger(EnvioNotificaciones.class);

    private final NotificacionRepository repositorio;
    private final NotificacionesClient cliente;
    private final ReintentosProperties reintentos;
    private final Clock reloj;

    /**
     * Crea el servicio de la aplicación, que mide el tiempo con el reloj del sistema.
     *
     * @param repositorio notificaciones guardadas
     * @param cliente cliente HTTP de Notificaciones
     * @param reintentos reglas de reintento (3 reintentos, cada 300 segundos)
     */
    @Autowired
    public EnvioNotificaciones(NotificacionRepository repositorio, NotificacionesClient cliente,
            ReintentosProperties reintentos) {
        this(repositorio, cliente, reintentos, Clock.systemUTC());
    }

    EnvioNotificaciones(NotificacionRepository repositorio, NotificacionesClient cliente,
            ReintentosProperties reintentos, Clock reloj) {
        this.repositorio = repositorio;
        this.cliente = cliente;
        this.reintentos = reintentos;
        this.reloj = reloj;
    }

    /**
     * Hace un intento de envío de una notificación "Pendiente" y guarda el resultado. Si ya no está "Pendiente" no
     * hace nada, y si la integración no está configurada tampoco cuenta el intento.
     *
     * @param id identificador de la notificación
     */
    public void intentarEnvio(Long id) {
        Optional<Notificacion> encontrada = repositorio.findById(id);
        if (encontrada.isEmpty() || !encontrada.get().estaPendiente()) {
            return;
        }
        Notificacion notificacion = encontrada.get();
        ResultadoEnvio resultado = cliente.enviarCuerpo(notificacion.getCuerpoEnvio(),
                "stock bajo, notificación " + id);
        if (resultado == ResultadoEnvio.DESACTIVADA) {
            return;
        }
        notificacion.registrarIntento(resultado == ResultadoEnvio.ENVIADA, Instant.now(reloj), reintentos.maximo());
        repositorio.save(notificacion);
        if (!notificacion.estaPendiente()) {
            LOG.info("La notificación {} quedó en estado {} tras {} intento(s)", id, notificacion.getEstado(),
                    notificacion.getIntentos());
        }
    }

    /**
     * Reintenta las notificaciones "Pendiente" cuyo último intento ocurrió hace al menos el intervalo configurado
     * (300 segundos, es decir, 5 minutos). Una falla inesperada en una notificación no impide reintentar las demás.
     *
     * @return cuántas notificaciones se intentaron enviar
     */
    public int reintentarVencidas() {
        Instant limite = Instant.now(reloj).minus(Duration.ofSeconds(reintentos.intervaloSegundos()));
        List<Long> ids = repositorio.findIdsPendientesDesde(limite);
        for (Long id : ids) {
            try {
                intentarEnvio(id);
            } catch (RuntimeException e) {
                LOG.error("Falla inesperada al reintentar la notificación {}", id, e);
            }
        }
        return ids.size();
    }
}
