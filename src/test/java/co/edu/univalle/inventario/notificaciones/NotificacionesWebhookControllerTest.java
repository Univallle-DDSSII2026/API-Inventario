package co.edu.univalle.inventario.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import co.edu.univalle.inventario.controller.NotificacionesWebhookController;
import co.edu.univalle.inventario.notificaciones.RecepcionNotificaciones.Resultado;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

class NotificacionesWebhookControllerTest {

    private final RecepcionNotificaciones recepcion = mock(RecepcionNotificaciones.class);
    private final NotificacionesWebhookController controlador = new NotificacionesWebhookController(recepcion);

    private ResponseEntity<Map<String, Object>> llamar(Resultado resultado) {
        byte[] cuerpo = new byte[0];
        when(recepcion.recibir("id", "marca", "firma", cuerpo)).thenReturn(resultado);
        return controlador.recibir("id", "marca", "firma", cuerpo);
    }

    @Test
    void deberia_responder_200_si_la_entrega_es_nueva_o_repetida() {
        // Act / Assert
        ResponseEntity<Map<String, Object>> nueva = llamar(Resultado.ACEPTADA);
        assertThat(nueva.getStatusCode().value()).isEqualTo(200);
        assertThat(nueva.getBody()).containsEntry("estado", "recibida");
        ResponseEntity<Map<String, Object>> repetida = llamar(Resultado.DUPLICADA);
        assertThat(repetida.getStatusCode().value()).isEqualTo(200);
        assertThat(repetida.getBody()).containsEntry("estado", "duplicada");
    }

    @Test
    void deberia_traducir_cada_rechazo_a_su_codigo_http() {
        // Act / Assert
        assertThat(llamar(Resultado.FIRMA_INVALIDA).getStatusCode().value()).isEqualTo(401);
        assertThat(llamar(Resultado.SOLICITUD_INVALIDA).getStatusCode().value()).isEqualTo(400);
        assertThat(llamar(Resultado.DESACTIVADA).getStatusCode().value()).isEqualTo(503);
        ResponseEntity<Map<String, Object>> fallo = llamar(Resultado.ERROR_DE_PROCESO);
        assertThat(fallo.getStatusCode().value()).isEqualTo(500);
        assertThat(fallo.getBody()).containsEntry("codigo", 500).containsKey("mensaje");
    }
}
