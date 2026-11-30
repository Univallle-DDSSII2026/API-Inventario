package co.edu.univalle.inventario.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class LimitadorPeticionesTest {

    /** Reloj que se adelanta a mano. */
    private static final class RelojManual extends Clock {
        private Instant ahora = Instant.parse("2026-11-28T10:00:00Z");

        void avanzar(Duration tiempo) {
            ahora = ahora.plus(tiempo);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zona) {
            return this;
        }

        @Override
        public Instant instant() {
            return ahora;
        }
    }

    @Test
    void deberia_permitir_hasta_el_limite_y_bloquear_la_siguiente() {
        // Arrange
        LimitadorPeticiones limitador = new LimitadorPeticiones(2, new RelojManual());

        // Act / Assert
        assertThat(limitador.registrar("fabricacion")).isZero();
        assertThat(limitador.registrar("fabricacion")).isZero();
        assertThat(limitador.registrar("fabricacion")).isPositive();
    }

    @Test
    void deberia_informar_los_segundos_que_faltan_para_la_nueva_ventana() {
        // Arrange
        RelojManual reloj = new RelojManual();
        LimitadorPeticiones limitador = new LimitadorPeticiones(1, reloj);
        limitador.registrar("fabricacion");
        reloj.avanzar(Duration.ofSeconds(20));

        // Act
        long espera = limitador.registrar("fabricacion");

        // Assert
        assertThat(espera).isEqualTo(40);
    }

    @Test
    void deberia_contar_cada_consumidor_por_separado() {
        // Arrange
        LimitadorPeticiones limitador = new LimitadorPeticiones(1, new RelojManual());
        limitador.registrar("fabricacion");

        // Act / Assert
        assertThat(limitador.registrar("fabricacion")).isPositive();
        assertThat(limitador.registrar("materiales")).isZero();
    }

    @Test
    void deberia_permitir_de_nuevo_cuando_pasa_el_minuto() {
        // Arrange
        RelojManual reloj = new RelojManual();
        LimitadorPeticiones limitador = new LimitadorPeticiones(1, reloj);
        limitador.registrar("fabricacion");
        assertThat(limitador.registrar("fabricacion")).isPositive();

        // Act
        reloj.avanzar(Duration.ofSeconds(60));

        // Assert
        assertThat(limitador.registrar("fabricacion")).isZero();
    }
}
