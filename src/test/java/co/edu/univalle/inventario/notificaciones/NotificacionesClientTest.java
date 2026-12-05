package co.edu.univalle.inventario.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Prueba el cliente contra un servidor HTTP falso que hace de API de Notificaciones.
 */
class NotificacionesClientTest {

    private static final NotificacionStock EVENTO = new NotificacionStock("STOCK_BAJO_INSUMO",
            EventoStock.DETECTADA, "MP-00001", "Acero", 4, 10);

    private HttpServer servidor;
    private final AtomicReference<String> metodo = new AtomicReference<>();
    private final AtomicReference<String> ruta = new AtomicReference<>();
    private final AtomicReference<String> llave = new AtomicReference<>();
    private final AtomicReference<String> cuerpo = new AtomicReference<>();

    @AfterEach
    void detener() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    private String iniciar(int estado) throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", intercambio -> {
            metodo.set(intercambio.getRequestMethod());
            ruta.set(intercambio.getRequestURI().getPath());
            llave.set(intercambio.getRequestHeaders().getFirst(NotificacionesClient.CABECERA_LLAVE));
            cuerpo.set(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] respuesta = "{\"mensaje\":\"ok\"}".getBytes(StandardCharsets.UTF_8);
            intercambio.sendResponseHeaders(estado, respuesta.length);
            intercambio.getResponseBody().write(respuesta);
            intercambio.close();
        });
        servidor.start();
        return "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    private static NotificacionesClient cliente(String url, String apiKey) {
        return new NotificacionesClient(new NotificacionesProperties(url, apiKey, 2));
    }

    @Test
    void deberia_enviar_post_con_la_llave_y_el_json_y_devolver_enviada_con_201() throws IOException {
        String url = iniciar(201);

        ResultadoEnvio resultado = cliente(url + "/", "llave-de-prueba").enviar(EVENTO);

        assertThat(resultado).isEqualTo(ResultadoEnvio.ENVIADA);
        assertThat(metodo.get()).isEqualTo("POST");
        assertThat(ruta.get()).isEqualTo("/notificaciones");
        assertThat(llave.get()).isEqualTo("llave-de-prueba");
        assertThat(cuerpo.get()).isEqualTo(EVENTO.aJson());
    }

    @Test
    void deberia_devolver_enviada_con_200_de_alerta_duplicada() throws IOException {
        assertThat(cliente(iniciar(200), "llave").enviar(EVENTO)).isEqualTo(ResultadoEnvio.ENVIADA);
    }

    @Test
    void deberia_devolver_rechazada_con_401_403_y_422() throws IOException {
        for (int estado : new int[] {401, 403, 422}) {
            String url = iniciar(estado);
            assertThat(cliente(url, "llave").enviar(EVENTO)).isEqualTo(ResultadoEnvio.RECHAZADA);
            servidor.stop(0);
        }
    }

    @Test
    void deberia_devolver_fallida_con_500() throws IOException {
        assertThat(cliente(iniciar(500), "llave").enviar(EVENTO)).isEqualTo(ResultadoEnvio.FALLIDA);
    }

    @Test
    void deberia_devolver_fallida_si_no_hay_conexion() throws IOException {
        String url = iniciar(201);
        servidor.stop(0);

        assertThat(cliente(url, "llave").enviar(EVENTO)).isEqualTo(ResultadoEnvio.FALLIDA);
    }

    @Test
    void deberia_devolver_fallida_si_la_url_no_es_valida() {
        assertThat(cliente("no es una url", "llave").enviar(EVENTO)).isEqualTo(ResultadoEnvio.FALLIDA);
    }

    @Test
    void deberia_omitir_el_envio_si_falta_la_url_o_la_llave() throws IOException {
        String url = iniciar(201);

        assertThat(cliente("", "llave").enviar(EVENTO)).isEqualTo(ResultadoEnvio.DESACTIVADA);
        assertThat(cliente(url, "").enviar(EVENTO)).isEqualTo(ResultadoEnvio.DESACTIVADA);
        assertThat(cliente(url, "  ").enviar(EVENTO)).isEqualTo(ResultadoEnvio.DESACTIVADA);
        assertThat(metodo.get()).isNull();
    }
}
