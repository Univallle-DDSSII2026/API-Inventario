package co.edu.univalle.inventario.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.EstadoExistencias;
import co.edu.univalle.inventario.model.Movimiento;
import co.edu.univalle.inventario.model.Notificacion;
import co.edu.univalle.inventario.model.TipoArticulo;
import co.edu.univalle.inventario.repository.NotificacionRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Prueba cuándo una salida genera la notificación de stock bajo (HU_CUTIT_17, criterios 1, 3, 4 y 6) y que el envío
 * ocurra solo después de confirmar la transacción de la salida.
 */
class NotificadorSalidaStockBajoTest {

    private final NotificacionRepository repositorio = mock(NotificacionRepository.class);
    private final EnvioNotificaciones envio = mock(EnvioNotificaciones.class);
    private final NotificadorSalidaStockBajo notificador = new NotificadorSalidaStockBajo(
            new NotificacionesProperties("http://notificaciones", "llave-de-prueba", 3), repositorio, envio,
            Runnable::run);

    private long siguienteId = 1;

    @BeforeEach
    void preparar() {
        when(repositorio.save(any(Notificacion.class))).thenAnswer(invocacion -> {
            Notificacion guardada = invocacion.getArgument(0);
            ReflectionTestUtils.setField(guardada, "id", siguienteId++);
            return guardada;
        });
    }

    @AfterEach
    void limpiar() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private static Articulo articulo(String codigo, String existencias, String umbral) {
        Articulo articulo = Articulo.nuevo(TipoArticulo.MATERIA_PRIMA, codigo, "Acero " + codigo, null, "kg");
        articulo.incrementarExistencias(new BigDecimal(existencias));
        articulo.definirUmbral(new BigDecimal(umbral));
        return articulo;
    }

    private static Movimiento salida(Articulo articulo) {
        return Movimiento.salidaPedido(articulo, BigDecimal.ONE, LocalDate.now(), "PED-2026-001", UUID.randomUUID());
    }

    /** Descuenta la salida y avisa, tal como lo hacen los servicios de salida. */
    private void registrarSalida(Articulo articulo, String cantidad) {
        EstadoExistencias antes = articulo.estadoExistencias();
        articulo.decrementarExistencias(new BigDecimal(cantidad));
        notificador.salidaRegistrada(articulo, antes, salida(articulo));
    }

    private Notificacion notificacionGuardada() {
        ArgumentCaptor<Notificacion> captor = ArgumentCaptor.forClass(Notificacion.class);
        verify(repositorio).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void deberia_guardar_la_notificacion_y_enviarla_si_la_salida_deja_el_articulo_en_stock_bajo() {
        Articulo acero = articulo("MP-00001", "20", "10");

        registrarSalida(acero, "12.5");

        Notificacion notificacion = notificacionGuardada();
        assertThat(notificacion.getEstado()).isEqualTo(Notificacion.PENDIENTE);
        assertThat(notificacion.getArticulo()).isSameAs(acero);
        assertThat(notificacion.getContenido())
                .contains("\"mensaje\":\"Stock bajo: el artículo MP-00001 – Acero MP-00001 quedó con 7.5 y su "
                        + "umbral mínimo es 10. Faltante: 2.5\"")
                .contains("\"origenSalida\":\"Pedido\"")
                .contains("\"referencia\":\"PED-2026-001\"");
        assertThat(notificacion.getCuerpoEnvio())
                .contains("\"evento\":\"DETECTADA\"")
                .contains("\"productoId\":\"MP-00001\"")
                .contains("\"stockActual\":7")
                .contains("\"stockMinimo\":10");
        verify(envio).intentarEnvio(1L);
    }

    @Test
    void no_deberia_notificar_si_el_articulo_ya_estaba_en_stock_bajo() {
        Articulo acero = articulo("MP-00001", "8", "10");

        registrarSalida(acero, "1");

        verify(repositorio, never()).save(any());
        verify(envio, never()).intentarEnvio(any());
    }

    @Test
    void no_deberia_notificar_si_el_articulo_sigue_en_estado_normal() {
        Articulo acero = articulo("MP-00001", "50", "10");

        registrarSalida(acero, "5");

        verify(repositorio, never()).save(any());
    }

    @Test
    void no_deberia_notificar_si_las_existencias_quedan_justo_en_el_umbral() {
        Articulo acero = articulo("MP-00001", "15", "10");

        registrarSalida(acero, "5");

        assertThat(acero.estadoExistencias()).isEqualTo(EstadoExistencias.NORMAL);
        verify(repositorio, never()).save(any());
    }

    @Test
    void deberia_notificar_de_nuevo_si_el_articulo_volvio_a_normal_y_otra_salida_lo_deja_bajo() {
        Articulo acero = articulo("MP-00001", "20", "10");
        registrarSalida(acero, "12");
        verify(repositorio, times(1)).save(any());

        registrarSalida(acero, "1");
        verify(repositorio, times(1)).save(any());

        acero.incrementarExistencias(new BigDecimal("30"));
        assertThat(acero.estadoExistencias()).isEqualTo(EstadoExistencias.NORMAL);
        registrarSalida(acero, "30");

        verify(repositorio, times(2)).save(any());
        verify(envio).intentarEnvio(1L);
        verify(envio).intentarEnvio(2L);
    }

    @Test
    void deberia_notificar_de_nuevo_si_el_umbral_subio_y_luego_bajo_y_una_salida_lo_deja_bajo() {
        Articulo acero = articulo("MP-00001", "20", "30");
        assertThat(acero.estadoExistencias()).isEqualTo(EstadoExistencias.STOCK_BAJO);
        acero.definirUmbral(new BigDecimal("10"));

        registrarSalida(acero, "12");

        verify(repositorio, times(1)).save(any());
    }

    @Test
    void deberia_notificar_una_vez_por_cada_articulo_que_queda_en_stock_bajo() {
        registrarSalida(articulo("MP-00001", "20", "10"), "12");
        registrarSalida(articulo("MP-00002", "20", "10"), "15");
        registrarSalida(articulo("MP-00003", "20", "10"), "2");

        verify(repositorio, times(2)).save(any());
        verify(envio).intentarEnvio(1L);
        verify(envio).intentarEnvio(2L);
    }

    @Test
    void no_deberia_hacer_nada_si_la_integracion_con_notificaciones_no_esta_configurada() {
        NotificadorSalidaStockBajo sinConfigurar = new NotificadorSalidaStockBajo(
                new NotificacionesProperties("", "", 3), repositorio, envio, Runnable::run);
        Articulo acero = articulo("MP-00001", "20", "10");
        EstadoExistencias antes = acero.estadoExistencias();
        acero.decrementarExistencias(new BigDecimal("12"));

        sinConfigurar.salidaRegistrada(acero, antes, salida(acero));

        verify(repositorio, never()).save(any());
        verify(envio, never()).intentarEnvio(any());
    }

    @Test
    void deberia_enviar_solo_despues_de_confirmar_la_transaccion_de_la_salida() {
        TransactionSynchronizationManager.initSynchronization();

        registrarSalida(articulo("MP-00001", "20", "10"), "12");
        verify(repositorio).save(any());
        verify(envio, never()).intentarEnvio(any());

        for (TransactionSynchronization sincronizacion : TransactionSynchronizationManager.getSynchronizations()) {
            sincronizacion.afterCommit();
        }
        verify(envio).intentarEnvio(1L);
    }

    @Test
    void no_deberia_enviar_si_la_transaccion_de_la_salida_se_revierte() {
        TransactionSynchronizationManager.initSynchronization();

        registrarSalida(articulo("MP-00001", "20", "10"), "12");
        for (TransactionSynchronization sincronizacion : TransactionSynchronizationManager.getSynchronizations()) {
            sincronizacion.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        }

        verify(envio, never()).intentarEnvio(any());
    }

    @Test
    void no_deberia_propagar_una_falla_inesperada_del_primer_envio() {
        doThrow(new IllegalStateException("falla")).when(envio).intentarEnvio(any());

        registrarSalida(articulo("MP-00001", "20", "10"), "12");

        verify(envio).intentarEnvio(1L);
    }
}
