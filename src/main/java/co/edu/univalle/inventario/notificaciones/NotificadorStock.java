package co.edu.univalle.inventario.notificaciones;

import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.EstadoExistencias;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Punto de entrada para avisar a Notificaciones cuando un movimiento cambia el estado de existencias de un
 * artículo. El envío ocurre después de confirmar la transacción y en otro hilo, así que no demora ni deshace el
 * movimiento si Notificaciones falla.
 *
 * <p>Uso desde un servicio de movimientos:
 * <pre>{@code
 * EstadoExistencias antes = articulo.estadoExistencias();
 * // ... registrar el movimiento y actualizar las existencias ...
 * notificadorStock.notificarCambio(articulo, antes);
 * }</pre>
 */
@Component
public class NotificadorStock {

    private static final Logger LOG = LoggerFactory.getLogger(NotificadorStock.class);

    private final NotificacionesClient cliente;
    private final Executor ejecutor;

    /**
     * Crea el notificador de la aplicación, que envía en hilos virtuales.
     *
     * @param cliente cliente HTTP de Notificaciones
     */
    @Autowired
    public NotificadorStock(NotificacionesClient cliente) {
        this(cliente, Executors.newVirtualThreadPerTaskExecutor());
    }

    NotificadorStock(NotificacionesClient cliente, Executor ejecutor) {
        this.cliente = cliente;
        this.ejecutor = ejecutor;
    }

    /**
     * Reporta el cambio de estado de un artículo tras un movimiento. Si quedó en stock bajo envía
     * {@code DETECTADA} (también si ya lo estaba, porque Notificaciones ignora los repetidos y así se recupera un
     * aviso que se hubiera perdido). Si estaba en stock bajo y ya no, envía {@code REPUESTO}. En los demás casos no
     * hace nada.
     *
     * @param articulo artículo con las existencias ya actualizadas
     * @param estadoAnterior estado de existencias antes del movimiento
     */
    public void notificarCambio(Articulo articulo, EstadoExistencias estadoAnterior) {
        EstadoExistencias estadoActual = articulo.estadoExistencias();
        EventoStock evento;
        if (estadoActual == EstadoExistencias.STOCK_BAJO) {
            evento = EventoStock.DETECTADA;
        } else if (estadoAnterior == EstadoExistencias.STOCK_BAJO) {
            evento = EventoStock.REPUESTO;
        } else {
            return;
        }
        NotificacionStock notificacion = NotificacionStock.desde(articulo, evento);
        despuesDeConfirmar(() -> ejecutor.execute(() -> enviarSinFallar(notificacion)));
    }

    /**
     * Reporta que un artículo salió de "Stock bajo" por un ingreso o un cambio de umbral: envía {@code REPUESTO} para
     * que Notificaciones cierre la alerta activa y pueda crear otra cuando el artículo vuelva a quedar bajo. Si el
     * artículo no estaba en stock bajo, o sigue estándolo, no envía nada. El envío ocurre después de confirmar la
     * transacción y en otro hilo, así que no demora ni deshace el movimiento si Notificaciones falla.
     *
     * @param articulo artículo con las existencias y el umbral ya actualizados
     * @param estadoAnterior estado de existencias antes del ingreso o del cambio de umbral
     */
    public void notificarReposicion(Articulo articulo, EstadoExistencias estadoAnterior) {
        if (estadoAnterior != EstadoExistencias.STOCK_BAJO
                || articulo.estadoExistencias() != EstadoExistencias.NORMAL) {
            return;
        }
        NotificacionStock notificacion = NotificacionStock.desde(articulo, EventoStock.REPUESTO);
        despuesDeConfirmar(() -> ejecutor.execute(() -> enviarSinFallar(notificacion)));
    }

    private void enviarSinFallar(NotificacionStock notificacion) {
        try {
            cliente.enviar(notificacion);
        } catch (RuntimeException e) {
            LOG.error("Falla inesperada al notificar {} de {}", notificacion.evento(), notificacion.productoId(), e);
        }
    }

    private static void despuesDeConfirmar(Runnable accion) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    accion.run();
                }
            });
        } else {
            accion.run();
        }
    }
}
