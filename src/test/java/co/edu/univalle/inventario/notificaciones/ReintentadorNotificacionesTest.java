package co.edu.univalle.inventario.notificaciones;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;

/**
 * Prueba que la tarea programada delegue en el servicio de envío.
 */
class ReintentadorNotificacionesTest {

    @Test
    void deberia_reintentar_las_notificaciones_vencidas_en_cada_ejecucion() {
        EnvioNotificaciones envio = mock(EnvioNotificaciones.class);

        new ReintentadorNotificaciones(envio).reintentar();

        verify(envio).reintentarVencidas();
    }
}
