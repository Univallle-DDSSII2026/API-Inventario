package co.edu.univalle.inventario.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import co.edu.univalle.inventario.notificaciones.RecepcionNotificaciones.Resultado;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class RecepcionNotificacionesTest {

    private static final String SECRETO = "secreto-de-prueba";
    private static final String MARCA = "2026-12-04T15:00:00Z";
    private static final Instant AHORA = Instant.parse("2026-12-04T15:01:00Z");
    private static final String JSON = "{\"id\":\"n-1\",\"tipo\":\"STOCK_BAJO_INSUMO\",\"equipoEmisor\":\"inventario\","
            + "\"equipoDestino\":\"inventario\",\"fechaRegistro\":\"2026-12-04T14:59:00Z\","
            + "\"mensaje\":\"Acero ñandú: stock 4, mínimo 10\",\"datos\":{\"productoId\":\"MP-00001\","
            + "\"stockActual\":4},\"campoNuevo\":true}";

    private final List<NotificacionEntregada> recibidas = new ArrayList<>();

    private RecepcionNotificaciones receptor(String secreto, ManejadorNotificacion... manejadores) {
        List<ManejadorNotificacion> lista = new ArrayList<>(List.of(recibidas::add));
        lista.addAll(List.of(manejadores));
        return new RecepcionNotificaciones(new NotificacionesWebhookProperties(secreto, 300),
                JsonMapper.builder().build(), lista, Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    private static byte[] cuerpo() {
        return JSON.getBytes(StandardCharsets.UTF_8);
    }

    private static String firma(String marca, byte[] cuerpo) {
        return FirmaWebhook.calcular(SECRETO, marca, cuerpo);
    }

    @Test
    void deberia_aceptar_una_entrega_firmada_y_pasarla_al_manejador() {
        // Arrange
        RecepcionNotificaciones receptor = receptor(SECRETO);

        // Act
        Resultado resultado = receptor.recibir("n-1", MARCA, firma(MARCA, cuerpo()), cuerpo());

        // Assert
        assertThat(resultado).isEqualTo(Resultado.ACEPTADA);
        assertThat(recibidas).hasSize(1);
        NotificacionEntregada n = recibidas.get(0);
        assertThat(n.id()).isEqualTo("n-1");
        assertThat(n.tipo()).isEqualTo("STOCK_BAJO_INSUMO");
        assertThat(n.equipoDestino()).isEqualTo("inventario");
        assertThat(n.mensaje()).isEqualTo("Acero ñandú: stock 4, mínimo 10");
        assertThat(n.datos()).containsEntry("productoId", "MP-00001");
    }

    @Test
    void deberia_ignorar_una_entrega_repetida_sin_volver_a_manejarla() {
        // Arrange
        RecepcionNotificaciones receptor = receptor(SECRETO);
        receptor.recibir("n-1", MARCA, firma(MARCA, cuerpo()), cuerpo());

        // Act
        Resultado resultado = receptor.recibir("n-1", MARCA, firma(MARCA, cuerpo()), cuerpo());

        // Assert
        assertThat(resultado).isEqualTo(Resultado.DUPLICADA);
        assertThat(recibidas).hasSize(1);
    }

    @Test
    void deberia_rechazar_una_firma_incorrecta_o_ausente_sin_manejarla() {
        // Arrange
        RecepcionNotificaciones receptor = receptor(SECRETO);

        // Act / Assert
        assertThat(receptor.recibir("n-1", MARCA, "abc", cuerpo())).isEqualTo(Resultado.FIRMA_INVALIDA);
        assertThat(receptor.recibir("n-1", MARCA, null, cuerpo())).isEqualTo(Resultado.FIRMA_INVALIDA);
        assertThat(receptor.recibir("n-1", null, firma(MARCA, cuerpo()), cuerpo()))
                .isEqualTo(Resultado.FIRMA_INVALIDA);
        assertThat(receptor.recibir("n-1", MARCA, firma(MARCA, cuerpo()), null)).isEqualTo(Resultado.FIRMA_INVALIDA);
        assertThat(recibidas).isEmpty();
    }

    @Test
    void deberia_rechazar_una_marca_de_tiempo_de_mas_de_cinco_minutos() {
        // Arrange
        RecepcionNotificaciones receptor = receptor(SECRETO);
        String vieja = "2026-12-04T14:54:59Z";
        String futura = "2026-12-04T15:06:01Z";

        // Act / Assert
        assertThat(receptor.recibir("n-1", vieja, firma(vieja, cuerpo()), cuerpo()))
                .isEqualTo(Resultado.FIRMA_INVALIDA);
        assertThat(receptor.recibir("n-1", futura, firma(futura, cuerpo()), cuerpo()))
                .isEqualTo(Resultado.FIRMA_INVALIDA);
        assertThat(receptor.recibir("n-1", "no es fecha", firma("no es fecha", cuerpo()), cuerpo()))
                .isEqualTo(Resultado.FIRMA_INVALIDA);
        assertThat(recibidas).isEmpty();
    }

    @Test
    void deberia_aceptar_la_marca_con_desfase_horario_explicito() {
        // Arrange
        RecepcionNotificaciones receptor = receptor(SECRETO);
        String marca = "2026-12-04T10:00:00-05:00";

        // Act
        Resultado resultado = receptor.recibir("n-1", marca, firma(marca, cuerpo()), cuerpo());

        // Assert
        assertThat(resultado).isEqualTo(Resultado.ACEPTADA);
    }

    @Test
    void deberia_quedar_desactivada_sin_secreto() {
        // Act
        Resultado resultado = receptor("").recibir("n-1", MARCA, firma(MARCA, cuerpo()), cuerpo());

        // Assert
        assertThat(resultado).isEqualTo(Resultado.DESACTIVADA);
        assertThat(recibidas).isEmpty();
    }

    @Test
    void deberia_rechazar_un_id_vacio_o_un_cuerpo_que_no_es_json() {
        // Arrange
        RecepcionNotificaciones receptor = receptor(SECRETO);
        byte[] basura = "esto no es json".getBytes(StandardCharsets.UTF_8);

        // Act / Assert
        assertThat(receptor.recibir(" ", MARCA, firma(MARCA, cuerpo()), cuerpo()))
                .isEqualTo(Resultado.SOLICITUD_INVALIDA);
        assertThat(receptor.recibir("n-2", MARCA, firma(MARCA, basura), basura))
                .isEqualTo(Resultado.SOLICITUD_INVALIDA);
        assertThat(recibidas).isEmpty();
    }

    @Test
    void deberia_pedir_reintento_si_un_manejador_falla_y_aceptar_el_reintento() {
        // Arrange
        int[] intentos = {0};
        ManejadorNotificacion falla = n -> {
            if (intentos[0]++ == 0) {
                throw new IllegalStateException("falla de prueba");
            }
        };
        RecepcionNotificaciones receptor = receptor(SECRETO, falla);

        // Act
        Resultado primero = receptor.recibir("n-1", MARCA, firma(MARCA, cuerpo()), cuerpo());
        Resultado segundo = receptor.recibir("n-1", MARCA, firma(MARCA, cuerpo()), cuerpo());

        // Assert
        assertThat(primero).isEqualTo(Resultado.ERROR_DE_PROCESO);
        assertThat(segundo).isEqualTo(Resultado.ACEPTADA);
    }

    @Test
    void deberia_entregar_la_notificacion_a_todos_los_manejadores() {
        // Arrange
        List<String> otros = new ArrayList<>();
        RecepcionNotificaciones receptor = receptor(SECRETO, n -> otros.add(n.id()));

        // Act
        receptor.recibir("n-1", MARCA, firma(MARCA, cuerpo()), cuerpo());

        // Assert
        assertThat(recibidas).hasSize(1);
        assertThat(otros).containsExactly("n-1");
    }
}
