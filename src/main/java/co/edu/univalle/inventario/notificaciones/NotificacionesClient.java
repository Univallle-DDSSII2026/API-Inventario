package co.edu.univalle.inventario.notificaciones;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Cliente HTTP de la API de Notificaciones. Nunca lanza excepciones: si algo falla devuelve el resultado y lo
 * registra en el log, para que una caída de Notificaciones no afecte los movimientos de inventario.
 */
@Component
public class NotificacionesClient {

    static final String CABECERA_LLAVE = "X-API-Key";

    private static final Logger LOG = LoggerFactory.getLogger(NotificacionesClient.class);

    private final NotificacionesProperties propiedades;
    private final HttpClient http;

    /**
     * Crea el cliente con la configuración de la aplicación.
     *
     * @param propiedades URL, llave y tiempo de espera de Notificaciones
     */
    public NotificacionesClient(NotificacionesProperties propiedades) {
        this.propiedades = propiedades;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(Math.max(1, propiedades.timeoutSegundos())))
                .build();
    }

    /**
     * Envía un evento de stock a POST /notificaciones. Repetir un {@code DETECTADA} es seguro: Notificaciones
     * responde 200 con {@code duplicada: true} y no crea otra alerta.
     *
     * @param notificacion evento que se reporta
     * @return qué pasó con el envío
     */
    public ResultadoEnvio enviar(NotificacionStock notificacion) {
        return enviarCuerpo(notificacion.aJson(), notificacion.evento() + " de " + notificacion.productoId());
    }

    /**
     * Envía a POST /notificaciones un cuerpo JSON ya armado. Lo usa el reintento de HU_CUTIT_17, que reenvía el
     * cuerpo guardado en la notificación para que los datos sean los de la salida y no los actuales del artículo.
     *
     * @param cuerpoJson cuerpo de la solicitud, con los seis campos del contrato
     * @param descripcion texto corto para el log (por ejemplo, "DETECTADA de MP-00001")
     * @return qué pasó con el envío
     */
    public ResultadoEnvio enviarCuerpo(String cuerpoJson, String descripcion) {
        if (!propiedades.activo()) {
            LOG.debug("Notificaciones no está configurada: se omite {}", descripcion);
            return ResultadoEnvio.DESACTIVADA;
        }
        try {
            HttpRequest solicitud = HttpRequest.newBuilder(URI.create(urlNotificaciones()))
                    .timeout(Duration.ofSeconds(Math.max(1, propiedades.timeoutSegundos())))
                    .header("Content-Type", "application/json")
                    .header(CABECERA_LLAVE, propiedades.apiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(cuerpoJson))
                    .build();
            HttpResponse<String> respuesta = http.send(solicitud, HttpResponse.BodyHandlers.ofString());
            return interpretar(descripcion, respuesta.statusCode());
        } catch (IOException | IllegalArgumentException e) {
            LOG.warn("No se pudo enviar {} a Notificaciones: {}", descripcion, e.toString());
            return ResultadoEnvio.FALLIDA;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LOG.warn("Se interrumpió el envío de {} a Notificaciones", descripcion);
            return ResultadoEnvio.FALLIDA;
        }
    }

    private ResultadoEnvio interpretar(String descripcion, int estado) {
        if (estado == 200 || estado == 201) {
            LOG.info("Notificaciones recibió {} (HTTP {})", descripcion, estado);
            return ResultadoEnvio.ENVIADA;
        }
        if (estado >= 400 && estado < 500) {
            LOG.error("Notificaciones rechazó {} con HTTP {}: revise la llave, el rol y los datos", descripcion,
                    estado);
            return ResultadoEnvio.RECHAZADA;
        }
        LOG.warn("Notificaciones respondió HTTP {} a {}", estado, descripcion);
        return ResultadoEnvio.FALLIDA;
    }

    private String urlNotificaciones() {
        String base = propiedades.url().trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/notificaciones";
    }
}
