package co.edu.univalle.inventario.notificaciones;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Valida y procesa las entregas que Notificaciones hace al callback: comprueba la firma y la antigüedad, ignora las
 * repetidas por {@code X-Notification-Id} (la entrega es al menos una vez) y pasa el resto a los
 * {@link ManejadorNotificacion}.
 *
 * <p>Los identificadores ya procesados se guardan en memoria durante 24 horas: alcanza para los reintentos de
 * Notificaciones (3 intentos cada 5 minutos). Si la aplicación se reinicia, un reintento podría procesarse de nuevo,
 * por eso los manejadores deben tolerar repeticiones.
 */
@Slf4j
@Component
public class RecepcionNotificaciones {

    /** Resultado de procesar una entrega. */
    public enum Resultado {
        /** Entrega válida y atendida. */
        ACEPTADA,
        /** Entrega ya procesada antes; se confirma sin repetirla. */
        DUPLICADA,
        /** Firma ausente, incorrecta o con marca de tiempo vencida. */
        FIRMA_INVALIDA,
        /** Cuerpo o identificador inválidos. */
        SOLICITUD_INVALIDA,
        /** La recepción no está configurada (falta el secreto). */
        DESACTIVADA,
        /** Un manejador falló: Notificaciones debe reintentar. */
        ERROR_DE_PROCESO
    }

    private static final Duration RETENCION = Duration.ofHours(24);

    private final NotificacionesWebhookProperties propiedades;
    private final JsonMapper mapeador;
    private final List<ManejadorNotificacion> manejadores;
    private final Clock reloj;
    private final Map<String, Instant> procesadas = new ConcurrentHashMap<>();

    /**
     * Crea el receptor de la aplicación.
     *
     * @param propiedades secreto y tolerancia configurados
     * @param mapeador lector de JSON
     * @param manejadores manejadores registrados en la aplicación
     */
    @Autowired
    public RecepcionNotificaciones(NotificacionesWebhookProperties propiedades, JsonMapper mapeador,
            List<ManejadorNotificacion> manejadores) {
        this(propiedades, mapeador, manejadores, Clock.systemUTC());
    }

    RecepcionNotificaciones(NotificacionesWebhookProperties propiedades, JsonMapper mapeador,
            List<ManejadorNotificacion> manejadores, Clock reloj) {
        this.propiedades = propiedades;
        this.mapeador = mapeador;
        this.manejadores = manejadores;
        this.reloj = reloj;
    }

    /**
     * Procesa una entrega.
     *
     * @param idNotificacion cabecera {@code X-Notification-Id}
     * @param timestamp cabecera {@code X-Timestamp}
     * @param firma cabecera {@code X-Signature}
     * @param cuerpo cuerpo crudo de la solicitud
     * @return qué ocurrió con la entrega
     */
    public Resultado recibir(String idNotificacion, String timestamp, String firma, byte[] cuerpo) {
        if (!propiedades.activo()) {
            return Resultado.DESACTIVADA;
        }
        if (!firmaValida(timestamp, firma, cuerpo)) {
            log.warn("Entrega de Notificaciones rechazada: firma o marca de tiempo inválidas");
            return Resultado.FIRMA_INVALIDA;
        }
        if (idNotificacion == null || idNotificacion.isBlank()) {
            return Resultado.SOLICITUD_INVALIDA;
        }
        NotificacionEntregada notificacion = leer(cuerpo);
        if (notificacion == null) {
            return Resultado.SOLICITUD_INVALIDA;
        }
        Instant ahora = reloj.instant();
        procesadas.values().removeIf(visto -> visto.plus(RETENCION).isBefore(ahora));
        if (procesadas.putIfAbsent(idNotificacion, ahora) != null) {
            return Resultado.DUPLICADA;
        }
        try {
            manejadores.forEach(manejador -> manejador.manejar(notificacion));
        } catch (RuntimeException e) {
            procesadas.remove(idNotificacion);
            log.error("Falló el manejo de la notificación {}", idNotificacion, e);
            return Resultado.ERROR_DE_PROCESO;
        }
        return Resultado.ACEPTADA;
    }

    private boolean firmaValida(String timestamp, String firma, byte[] cuerpo) {
        if (timestamp == null || timestamp.isBlank() || firma == null || cuerpo == null) {
            return false;
        }
        Instant enviado;
        try {
            enviado = OffsetDateTime.parse(timestamp.trim()).toInstant();
        } catch (DateTimeParseException e) {
            return false;
        }
        Duration diferencia = Duration.between(enviado, reloj.instant()).abs();
        if (diferencia.compareTo(Duration.ofSeconds(propiedades.toleranciaSegundos())) > 0) {
            return false;
        }
        return FirmaWebhook.coincide(propiedades.secreto(), timestamp, cuerpo, firma);
    }

    private NotificacionEntregada leer(byte[] cuerpo) {
        try {
            return mapeador.readValue(cuerpo, NotificacionEntregada.class);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
