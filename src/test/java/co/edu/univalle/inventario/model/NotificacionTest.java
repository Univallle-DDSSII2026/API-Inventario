package co.edu.univalle.inventario.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

/**
 * Prueba los estados de la notificación y sus reintentos (HU_CUTIT_17, criterios 7, 8, 9 y 10).
 */
class NotificacionTest {

    private static final int REINTENTOS = 3;
    private static final Instant T0 = Instant.parse("2026-12-07T10:00:00Z");

    private static Notificacion nueva() {
        return Notificacion.pendiente(null, "{\"mensaje\":\"x\"}", "{\"tipo\":\"STOCK_BAJO_INSUMO\"}", T0);
    }

    @Test
    void deberia_nacer_pendiente_y_sin_intentos() {
        Notificacion notificacion = nueva();

        assertThat(notificacion.getEstado()).isEqualTo(Notificacion.PENDIENTE);
        assertThat(notificacion.estaPendiente()).isTrue();
        assertThat(notificacion.getIntentos()).isZero();
        assertThat(notificacion.getFechaCreacion()).isEqualTo(T0);
        assertThat(notificacion.getFechaUltimoIntento()).isNull();
        assertThat(notificacion.getFechaEnvio()).isNull();
    }

    @Test
    void deberia_quedar_enviada_con_la_fecha_del_envio_si_se_confirma_en_el_primer_intento() {
        Notificacion notificacion = nueva();

        notificacion.registrarIntento(true, T0.plusSeconds(1), REINTENTOS);

        assertThat(notificacion.getEstado()).isEqualTo(Notificacion.ENVIADA);
        assertThat(notificacion.estaPendiente()).isFalse();
        assertThat(notificacion.getFechaEnvio()).isEqualTo(T0.plusSeconds(1));
        assertThat(notificacion.getIntentos()).isEqualTo(1);
    }

    @Test
    void deberia_seguir_pendiente_con_la_fecha_del_intento_fallido_si_falla_el_primer_envio() {
        Notificacion notificacion = nueva();

        notificacion.registrarIntento(false, T0.plusSeconds(2), REINTENTOS);

        assertThat(notificacion.getEstado()).isEqualTo(Notificacion.PENDIENTE);
        assertThat(notificacion.getFechaUltimoIntento()).isEqualTo(T0.plusSeconds(2));
        assertThat(notificacion.getFechaEnvio()).isNull();
        assertThat(notificacion.getIntentos()).isEqualTo(1);
    }

    @Test
    void deberia_pasar_de_pendiente_a_enviada_si_un_reintento_es_confirmado() {
        Notificacion notificacion = nueva();
        notificacion.registrarIntento(false, T0, REINTENTOS);

        notificacion.registrarIntento(true, T0.plusSeconds(300), REINTENTOS);

        assertThat(notificacion.getEstado()).isEqualTo(Notificacion.ENVIADA);
        assertThat(notificacion.getFechaEnvio()).isEqualTo(T0.plusSeconds(300));
        assertThat(notificacion.getIntentos()).isEqualTo(2);
    }

    @Test
    void deberia_pasar_a_no_enviada_solo_cuando_fallan_el_primer_envio_y_los_tres_reintentos() {
        Notificacion notificacion = nueva();

        notificacion.registrarIntento(false, T0, REINTENTOS);
        notificacion.registrarIntento(false, T0.plusSeconds(300), REINTENTOS);
        notificacion.registrarIntento(false, T0.plusSeconds(600), REINTENTOS);
        assertThat(notificacion.getEstado()).isEqualTo(Notificacion.PENDIENTE);

        notificacion.registrarIntento(false, T0.plusSeconds(900), REINTENTOS);

        assertThat(notificacion.getEstado()).isEqualTo(Notificacion.NO_ENVIADA);
        assertThat(notificacion.estaPendiente()).isFalse();
        assertThat(notificacion.getIntentos()).isEqualTo(4);
        assertThat(notificacion.getFechaUltimoIntento()).isEqualTo(T0.plusSeconds(900));
        assertThat(notificacion.getFechaEnvio()).isNull();
    }
}
