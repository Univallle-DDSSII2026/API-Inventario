package co.edu.univalle.inventario.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.univalle.inventario.model.Notificacion;
import co.edu.univalle.inventario.repository.NotificacionRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Prueba el envío y los reintentos de las notificaciones (HU_CUTIT_17, criterios 7 a 10), con un reloj manual para
 * recorrer los 5 minutos entre intentos sin esperar.
 */
class EnvioNotificacionesTest {

    private static final Instant T0 = Instant.parse("2026-12-07T10:00:00Z");
    private static final String CUERPO = "{\"tipo\":\"STOCK_BAJO_INSUMO\",\"evento\":\"DETECTADA\"}";

    private final NotificacionRepository repositorio = mock(NotificacionRepository.class);
    private final NotificacionesClient cliente = mock(NotificacionesClient.class);
    private final RelojManual reloj = new RelojManual(T0);
    private final EnvioNotificaciones envio =
            new EnvioNotificaciones(repositorio, cliente, new ReintentosProperties(3, 300, 10), reloj);

    private Notificacion notificacion;

    @BeforeEach
    void preparar() {
        notificacion = Notificacion.pendiente(null, "{}", CUERPO, T0);
        ReflectionTestUtils.setField(notificacion, "id", 1L);
        when(repositorio.findById(1L)).thenReturn(Optional.of(notificacion));
    }

    /** Reloj que solo avanza cuando la prueba lo pide. */
    private static final class RelojManual extends Clock {

        private Instant ahora;

        RelojManual(Instant inicio) {
            this.ahora = inicio;
        }

        void avanzar(Duration duracion) {
            ahora = ahora.plus(duracion);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zona) {
            return this;
        }

        @Override
        public Instant instant() {
            return ahora;
        }
    }

    /** Simula la consulta del repositorio: pendientes cuyo último intento (o creación) ya cumplió el límite. */
    private void simularConsultaDePendientes() {
        when(repositorio.findIdsPendientesDesde(any())).thenAnswer(invocacion -> {
            Instant limite = invocacion.getArgument(0);
            Instant referencia = notificacion.getFechaUltimoIntento() != null
                    ? notificacion.getFechaUltimoIntento() : notificacion.getFechaCreacion();
            boolean vencida = notificacion.estaPendiente() && !referencia.isAfter(limite);
            return vencida ? List.of(1L) : List.of();
        });
    }

    @Test
    void deberia_guardar_enviada_con_la_fecha_del_envio_si_notificaciones_confirma() {
        when(cliente.enviarCuerpo(eq(CUERPO), anyString())).thenReturn(ResultadoEnvio.ENVIADA);
        reloj.avanzar(Duration.ofSeconds(2));

        envio.intentarEnvio(1L);

        assertThat(notificacion.getEstado()).isEqualTo(Notificacion.ENVIADA);
        assertThat(notificacion.getFechaEnvio()).isEqualTo(T0.plusSeconds(2));
        assertThat(notificacion.getIntentos()).isEqualTo(1);
        verify(repositorio).save(notificacion);
    }

    @Test
    void deberia_guardar_pendiente_con_la_fecha_del_intento_si_falla_el_envio() {
        when(cliente.enviarCuerpo(anyString(), anyString())).thenReturn(ResultadoEnvio.FALLIDA);
        reloj.avanzar(Duration.ofSeconds(3));

        envio.intentarEnvio(1L);

        assertThat(notificacion.getEstado()).isEqualTo(Notificacion.PENDIENTE);
        assertThat(notificacion.getFechaUltimoIntento()).isEqualTo(T0.plusSeconds(3));
        assertThat(notificacion.getFechaEnvio()).isNull();
        verify(repositorio).save(notificacion);
    }

    @Test
    void deberia_contar_como_fallo_un_rechazo_de_notificaciones() {
        when(cliente.enviarCuerpo(anyString(), anyString())).thenReturn(ResultadoEnvio.RECHAZADA);

        envio.intentarEnvio(1L);

        assertThat(notificacion.getEstado()).isEqualTo(Notificacion.PENDIENTE);
        assertThat(notificacion.getIntentos()).isEqualTo(1);
    }

    @Test
    void no_deberia_contar_el_intento_si_la_integracion_esta_desactivada() {
        when(cliente.enviarCuerpo(anyString(), anyString())).thenReturn(ResultadoEnvio.DESACTIVADA);

        envio.intentarEnvio(1L);

        assertThat(notificacion.getIntentos()).isZero();
        assertThat(notificacion.getEstado()).isEqualTo(Notificacion.PENDIENTE);
        verify(repositorio, never()).save(any());
    }

    @Test
    void no_deberia_enviar_si_la_notificacion_no_existe_o_ya_no_esta_pendiente() {
        when(repositorio.findById(99L)).thenReturn(Optional.empty());
        notificacion.registrarIntento(true, T0, 3);

        envio.intentarEnvio(99L);
        envio.intentarEnvio(1L);

        verify(cliente, never()).enviarCuerpo(anyString(), anyString());
    }

    @Test
    void deberia_reintentar_cada_5_minutos_hasta_3_veces_y_quedar_no_enviada() {
        when(cliente.enviarCuerpo(anyString(), anyString())).thenReturn(ResultadoEnvio.FALLIDA);
        simularConsultaDePendientes();

        envio.intentarEnvio(1L);
        assertThat(notificacion.getEstado()).isEqualTo(Notificacion.PENDIENTE);

        reloj.avanzar(Duration.ofMinutes(4));
        assertThat(envio.reintentarVencidas()).isZero();

        for (int reintento = 1; reintento <= 3; reintento++) {
            reloj.avanzar(Duration.ofMinutes(reintento == 1 ? 1 : 5));
            assertThat(envio.reintentarVencidas()).isEqualTo(1);
        }

        assertThat(notificacion.getEstado()).isEqualTo(Notificacion.NO_ENVIADA);
        assertThat(notificacion.getIntentos()).isEqualTo(4);
        assertThat(notificacion.getFechaUltimoIntento()).isEqualTo(T0.plus(Duration.ofMinutes(15)));

        reloj.avanzar(Duration.ofMinutes(30));
        assertThat(envio.reintentarVencidas()).isZero();
        verify(cliente, times(4)).enviarCuerpo(eq(CUERPO), anyString());
    }

    @Test
    void deberia_pasar_a_enviada_y_dejar_de_reintentar_si_un_reintento_es_confirmado() {
        when(cliente.enviarCuerpo(anyString(), anyString()))
                .thenReturn(ResultadoEnvio.FALLIDA, ResultadoEnvio.ENVIADA);
        simularConsultaDePendientes();

        envio.intentarEnvio(1L);
        reloj.avanzar(Duration.ofMinutes(5));
        envio.reintentarVencidas();

        assertThat(notificacion.getEstado()).isEqualTo(Notificacion.ENVIADA);
        assertThat(notificacion.getFechaEnvio()).isEqualTo(T0.plus(Duration.ofMinutes(5)));
        reloj.avanzar(Duration.ofMinutes(30));
        assertThat(envio.reintentarVencidas()).isZero();
        verify(cliente, times(2)).enviarCuerpo(anyString(), anyString());
    }

    @Test
    void deberia_seguir_con_las_demas_si_una_notificacion_falla_de_forma_inesperada() {
        Notificacion otra = Notificacion.pendiente(null, "{}", CUERPO, T0);
        ReflectionTestUtils.setField(otra, "id", 2L);
        when(repositorio.findIdsPendientesDesde(any())).thenReturn(List.of(5L, 2L));
        when(repositorio.findById(5L)).thenThrow(new IllegalStateException("base caída"));
        when(repositorio.findById(2L)).thenReturn(Optional.of(otra));
        when(cliente.enviarCuerpo(anyString(), anyString())).thenReturn(ResultadoEnvio.ENVIADA);

        int intentadas = envio.reintentarVencidas();

        assertThat(intentadas).isEqualTo(2);
        assertThat(otra.getEstado()).isEqualTo(Notificacion.ENVIADA);
    }

    @Test
    void deberia_buscar_las_pendientes_con_el_limite_de_5_minutos_atras() {
        when(repositorio.findIdsPendientesDesde(any())).thenReturn(List.of());
        reloj.avanzar(Duration.ofMinutes(20));

        envio.reintentarVencidas();

        verify(repositorio).findIdsPendientesDesde(T0.plus(Duration.ofMinutes(15)));
    }
}
