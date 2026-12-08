package co.edu.univalle.inventario.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.EstadoExistencias;
import co.edu.univalle.inventario.model.TipoArticulo;
import java.math.BigDecimal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Prueba cuándo se notifica: stock bajo (DETECTADA), reposición (REPUESTO) y el envío solo tras confirmar.
 */
class NotificadorStockTest {

    private final NotificacionesClient cliente = mock(NotificacionesClient.class);
    private final NotificadorStock notificador = new NotificadorStock(cliente, Runnable::run);

    @AfterEach
    void limpiar() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private static Articulo articulo(String existencias, String umbral) {
        Articulo articulo = Articulo.nuevo(TipoArticulo.MATERIA_PRIMA, "MP-00001", "Acero", null, "kg");
        ReflectionTestUtils.setField(articulo, "existencias", new BigDecimal(existencias));
        ReflectionTestUtils.setField(articulo, "umbralMinimo", new BigDecimal(umbral));
        return articulo;
    }

    private NotificacionStock enviada() {
        ArgumentCaptor<NotificacionStock> captor = ArgumentCaptor.forClass(NotificacionStock.class);
        verify(cliente).enviar(captor.capture());
        return captor.getValue();
    }

    @Test
    void deberia_enviar_detectada_si_el_articulo_queda_en_stock_bajo() {
        notificador.notificarCambio(articulo("4", "10"), EstadoExistencias.NORMAL);

        NotificacionStock n = enviada();
        assertThat(n.evento()).isEqualTo(EventoStock.DETECTADA);
        assertThat(n.productoId()).isEqualTo("MP-00001");
        assertThat(n.stockActual()).isEqualTo(4);
    }

    @Test
    void deberia_reenviar_detectada_si_ya_estaba_en_stock_bajo() {
        notificador.notificarCambio(articulo("3", "10"), EstadoExistencias.STOCK_BAJO);

        assertThat(enviada().evento()).isEqualTo(EventoStock.DETECTADA);
    }

    @Test
    void deberia_enviar_repuesto_si_estaba_en_stock_bajo_y_ya_no() {
        notificador.notificarCambio(articulo("40", "10"), EstadoExistencias.STOCK_BAJO);

        assertThat(enviada().evento()).isEqualTo(EventoStock.REPUESTO);
    }

    @Test
    void no_deberia_enviar_nada_si_el_articulo_sigue_normal() {
        notificador.notificarCambio(articulo("40", "10"), EstadoExistencias.NORMAL);

        verify(cliente, never()).enviar(any());
    }

    @Test
    void deberia_enviar_solo_despues_de_confirmar_la_transaccion() {
        TransactionSynchronizationManager.initSynchronization();

        notificador.notificarCambio(articulo("4", "10"), EstadoExistencias.NORMAL);
        verify(cliente, never()).enviar(any());

        for (TransactionSynchronization sincronizacion : TransactionSynchronizationManager.getSynchronizations()) {
            sincronizacion.afterCommit();
        }
        verify(cliente, times(1)).enviar(any());
    }

    @Test
    void no_deberia_enviar_si_la_transaccion_se_revierte() {
        TransactionSynchronizationManager.initSynchronization();

        notificador.notificarCambio(articulo("4", "10"), EstadoExistencias.NORMAL);
        for (TransactionSynchronization sincronizacion : TransactionSynchronizationManager.getSynchronizations()) {
            sincronizacion.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        }

        verify(cliente, never()).enviar(any());
    }

    @Test
    void no_deberia_propagar_una_falla_inesperada_del_cliente() {
        when(cliente.enviar(any())).thenThrow(new IllegalStateException("falla"));

        notificador.notificarCambio(articulo("4", "10"), EstadoExistencias.NORMAL);

        verify(cliente).enviar(any());
    }

    @Test
    void deberia_enviar_repuesto_si_un_ingreso_saca_al_articulo_de_stock_bajo() {
        notificador.notificarReposicion(articulo("40", "10"), EstadoExistencias.STOCK_BAJO);

        NotificacionStock n = enviada();
        assertThat(n.evento()).isEqualTo(EventoStock.REPUESTO);
        assertThat(n.productoId()).isEqualTo("MP-00001");
        assertThat(n.stockActual()).isEqualTo(40);
        assertThat(n.stockMinimo()).isEqualTo(10);
    }

    @Test
    void no_deberia_enviar_repuesto_si_el_articulo_ya_estaba_normal() {
        notificador.notificarReposicion(articulo("40", "10"), EstadoExistencias.NORMAL);

        verify(cliente, never()).enviar(any());
    }

    @Test
    void no_deberia_enviar_repuesto_si_el_articulo_sigue_en_stock_bajo() {
        notificador.notificarReposicion(articulo("4", "10"), EstadoExistencias.STOCK_BAJO);

        verify(cliente, never()).enviar(any());
    }

    @Test
    void deberia_enviar_repuesto_solo_despues_de_confirmar_la_transaccion() {
        TransactionSynchronizationManager.initSynchronization();

        notificador.notificarReposicion(articulo("40", "10"), EstadoExistencias.STOCK_BAJO);
        verify(cliente, never()).enviar(any());

        for (TransactionSynchronization sincronizacion : TransactionSynchronizationManager.getSynchronizations()) {
            sincronizacion.afterCommit();
        }
        verify(cliente, times(1)).enviar(any());
    }

    @Test
    void no_deberia_propagar_una_falla_inesperada_al_enviar_repuesto() {
        when(cliente.enviar(any())).thenThrow(new IllegalStateException("falla"));

        notificador.notificarReposicion(articulo("40", "10"), EstadoExistencias.STOCK_BAJO);

        verify(cliente).enviar(any());
    }
}
