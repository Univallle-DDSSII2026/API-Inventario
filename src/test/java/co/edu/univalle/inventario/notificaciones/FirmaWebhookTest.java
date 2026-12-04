package co.edu.univalle.inventario.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class FirmaWebhookTest {

    private static final String SECRETO = "secreto-de-prueba";
    private static final String MARCA = "2026-12-04T15:00:00Z";
    private static final byte[] CUERPO = "{\"id\":\"abc\"}".getBytes(StandardCharsets.UTF_8);
    private static final String FIRMA = "745be9c14c2d47bfc39205267dedfadb21e3c9e171773bff4911b7421401d367";

    @Test
    void deberia_calcular_el_hmac_sha256_de_marca_punto_cuerpo() {
        // Act
        String firma = FirmaWebhook.calcular(SECRETO, MARCA, CUERPO);

        // Assert
        assertThat(firma).isEqualTo(FIRMA);
    }

    @Test
    void deberia_aceptar_la_firma_correcta_aunque_venga_en_mayusculas() {
        // Act / Assert
        assertThat(FirmaWebhook.coincide(SECRETO, MARCA, CUERPO, FIRMA)).isTrue();
        assertThat(FirmaWebhook.coincide(SECRETO, MARCA, CUERPO, FIRMA.toUpperCase())).isTrue();
    }

    @Test
    void deberia_rechazar_si_cambia_el_secreto_la_marca_el_cuerpo_o_la_firma() {
        // Act / Assert
        assertThat(FirmaWebhook.coincide("otro", MARCA, CUERPO, FIRMA)).isFalse();
        assertThat(FirmaWebhook.coincide(SECRETO, "2026-12-04T15:00:01Z", CUERPO, FIRMA)).isFalse();
        assertThat(FirmaWebhook.coincide(SECRETO, MARCA, "{\"id\":\"abd\"}".getBytes(StandardCharsets.UTF_8), FIRMA))
                .isFalse();
        assertThat(FirmaWebhook.coincide(SECRETO, MARCA, CUERPO, "0000")).isFalse();
        assertThat(FirmaWebhook.coincide(SECRETO, MARCA, CUERPO, null)).isFalse();
    }
}
