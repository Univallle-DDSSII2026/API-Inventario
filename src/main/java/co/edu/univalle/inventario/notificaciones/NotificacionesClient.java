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
        if (!propiedades.activo()) {
            LOG.debug("Notificaciones no está configurada: se omite {} de {}", notificacion.evento(),
                    notificacion.productoId());
            return ResultadoEnvio.DESACTIVADA;
        }
        try {
            HttpRequest solicitud = HttpRequest.newBuilder(URI.create(urlNotificaciones()))
                    .timeout(Duration.ofSeconds(Math.max(1, propiedades.timeoutSegundos())))
                    .header("Content-Type", "application/json")
                    .header(CABECERA_LLAVE, propiedades.apiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(notificacion.aJson()))
                    .build();
            HttpResponse<String> respuesta = http.send(solicitud, HttpResponse.BodyHandlers.ofString());
            return interpretar(notificacion, respuesta.statusCode());
        } catch (IOException | IllegalArgumentException e) {
            LOG.warn("No se pudo enviar {} de {} a Notificaciones: {}", notificacion.evento(),
                    notificacion.productoId(), e.toString());
            return ResultadoEnvio.FALLIDA;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LOG.warn("Se interrumpió el envío de {} de {} a Notificaciones", notificacion.evento(),
                    notificacion.productoId());
            return ResultadoEnvio.FALLIDA;
        }
    }

    private ResultadoEnvio interpretar(NotificacionStock notificacion, int estado) {
        if (estado == 200 || estado == 201) {
            LOG.info("Notificaciones recibió {} de {} (HTTP {})", notificacion.evento(),
                    notificacion.productoId(), estado);
            return ResultadoEnvio.ENVIADA;
        }
        if (estado >= 400 && estado < 500) {
            LOG.error("Notificaciones rechazó {} de {} con HTTP {}: revise la llave, el rol y los datos",
                    notificacion.evento(), notificacion.productoId(), estado);
            return ResultadoEnvio.RECHAZADA;
        }
        LOG.warn("Notificaciones respondió HTTP {} a {} de {}", estado, notificacion.evento(),
                notificacion.productoId());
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
