package co.edu.univalle.inventario.notificaciones;

import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.EstadoExistencias;
import co.edu.univalle.inventario.model.Movimiento;
import co.edu.univalle.inventario.model.Notificacion;
import co.edu.univalle.inventario.repository.NotificacionRepository;
import java.time.Instant;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Avisa al supervisor de producción cuando una salida deja un artículo en "Stock bajo" (HU_CUTIT_17, criterios 1 a
 * 6). Lo llaman las salidas por pedido (HU_CUTIT_04 y 05) y por fabricación (HU_CUTIT_12) después de descontar cada
 * línea.
 *
 * <p>La notificación se guarda "Pendiente" en la misma transacción de la salida, así que existe solo si la salida
 * se confirma. El primer envío ocurre después de confirmar y en otro hilo: si Notificaciones falla o tarda, la salida
 * ya registrada no se revierte ni se demora. Los reintentos los hace {@link ReintentadorNotificaciones}.
 */
@Component
public class NotificadorSalidaStockBajo {

    private static final Logger LOG = LoggerFactory.getLogger(NotificadorSalidaStockBajo.class);

    private final NotificacionesProperties propiedades;
    private final NotificacionRepository repositorio;
    private final EnvioNotificaciones envio;
    private final Executor ejecutor;

    /**
     * Crea el notificador de la aplicación, que hace el primer envío en un hilo virtual.
     *
     * @param propiedades configuración de la conexión con Notificaciones
     * @param repositorio notificaciones guardadas
     * @param envio servicio que envía y reintenta
     */
    @Autowired
    public NotificadorSalidaStockBajo(NotificacionesProperties propiedades, NotificacionRepository repositorio,
            EnvioNotificaciones envio) {
        this(propiedades, repositorio, envio, Executors.newVirtualThreadPerTaskExecutor());
    }

    NotificadorSalidaStockBajo(NotificacionesProperties propiedades, NotificacionRepository repositorio,
            EnvioNotificaciones envio, Executor ejecutor) {
        this.propiedades = propiedades;
        this.repositorio = repositorio;
        this.envio = envio;
        this.ejecutor = ejecutor;
    }

    /**
     * Notifica si la salida hizo pasar al artículo de "Normal" a "Stock bajo". Si ya estaba en "Stock bajo" no envía
     * nada (criterio 3); si volvió a "Normal" por un ingreso o un cambio de umbral y una salida lo deja otra vez
     * bajo, notifica de nuevo (criterio 4). Sin URL o sin llave de Notificaciones no hace nada.
     *
     * @param articulo artículo con las existencias ya descontadas
     * @param estadoAnterior estado de existencias antes de descontar la salida
     * @param salida movimiento de salida registrado (de él salen el origen, la referencia y la hora)
     */
    public void salidaRegistrada(Articulo articulo, EstadoExistencias estadoAnterior, Movimiento salida) {
        if (!propiedades.activo()) {
            return;
        }
        boolean pasoABajo = estadoAnterior == EstadoExistencias.NORMAL
                && articulo.estadoExistencias() == EstadoExistencias.STOCK_BAJO;
        if (!pasoABajo) {
            return;
        }
        ContenidoStockBajo contenido = ContenidoStockBajo.desde(articulo, salida);
        String cuerpoEnvio = NotificacionStock.desde(articulo, EventoStock.DETECTADA).aJson();
        Notificacion notificacion = Notificacion.pendiente(articulo, contenido.aJson(), cuerpoEnvio, Instant.now());
        repositorio.save(notificacion);
        despuesDeConfirmar(() -> ejecutor.execute(() -> primerEnvio(notificacion.getId())));
    }

    private void primerEnvio(Long id) {
        try {
            envio.intentarEnvio(id);
        } catch (RuntimeException e) {
            LOG.error("Falla inesperada al enviar la notificación {}: se reintentará", id, e);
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
