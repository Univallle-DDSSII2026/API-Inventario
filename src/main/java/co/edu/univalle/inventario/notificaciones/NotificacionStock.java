package co.edu.univalle.inventario.notificaciones;

import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.TipoArticulo;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Evento de stock bajo tal como lo pide POST /notificaciones de la API de Notificaciones (contrato v0.6.0).
 *
 * <p>El contrato exige {@code stockActual} y {@code stockMinimo} enteros entre 0 y 1.000.000. Las existencias de
 * Inventario pueden ser decimales, así que se redondean hacia abajo (75,25 se envía como 75).
 *
 * @param tipo {@code STOCK_BAJO_PRODUCTO} para productos terminados y {@code STOCK_BAJO_INSUMO} para los demás
 * @param evento {@code DETECTADA} para activar la alerta y {@code REPUESTO} para resolverla
 * @param productoId código del artículo, por ejemplo MP-00001
 * @param nombre nombre del artículo (máximo 100 caracteres)
 * @param stockActual existencias actuales, redondeadas hacia abajo
 * @param stockMinimo umbral mínimo, redondeado hacia abajo
 */
public record NotificacionStock(String tipo, EventoStock evento, String productoId, String nombre,
                                int stockActual, int stockMinimo) {

    static final String TIPO_PRODUCTO = "STOCK_BAJO_PRODUCTO";
    static final String TIPO_INSUMO = "STOCK_BAJO_INSUMO";
    static final int MAXIMO_STOCK = 1_000_000;
    static final int MAXIMO_NOMBRE = 100;

    /**
     * Toma una foto de los datos del artículo en este momento (la entidad puede cambiar antes del envío).
     *
     * @param articulo artículo con las existencias ya actualizadas
     * @param evento evento que se reporta
     * @return el evento listo para enviarse
     */
    public static NotificacionStock desde(Articulo articulo, EventoStock evento) {
        String tipo = articulo.getTipo() == TipoArticulo.PRODUCTO_TERMINADO ? TIPO_PRODUCTO : TIPO_INSUMO;
        String nombre = articulo.getNombre();
        if (nombre.length() > MAXIMO_NOMBRE) {
            nombre = nombre.substring(0, MAXIMO_NOMBRE);
        }
        return new NotificacionStock(tipo, evento, articulo.getCodigo(), nombre,
                aEntero(articulo.getExistencias()), aEntero(articulo.getUmbralMinimo()));
    }

    private static int aEntero(BigDecimal valor) {
        BigDecimal abajo = valor.setScale(0, RoundingMode.FLOOR);
        if (abajo.signum() < 0) {
            return 0;
        }
        return abajo.min(BigDecimal.valueOf(MAXIMO_STOCK)).intValue();
    }

    /**
     * Cuerpo JSON de la solicitud.
     *
     * @return el JSON con los seis campos del contrato
     */
    public String aJson() {
        return "{\"tipo\":" + texto(tipo) + ",\"evento\":" + texto(evento.name())
                + ",\"productoId\":" + texto(productoId) + ",\"nombre\":" + texto(nombre)
                + ",\"stockActual\":" + stockActual + ",\"stockMinimo\":" + stockMinimo + "}";
    }

    /** Convierte un texto en un literal JSON entre comillas, con los caracteres especiales escapados. */
    static String texto(String valor) {
        StringBuilder json = new StringBuilder("\"");
        for (char c : valor.toCharArray()) {
            if (c == '"') {
                json.append("\\\"");
            } else if (c == '\\') {
                json.append("\\\\");
            } else if (c == '\n') {
                json.append("\\n");
            } else if (c == '\r') {
                json.append("\\r");
            } else if (c == '\t') {
                json.append("\\t");
            } else if (c < 0x20) {
                json.append(String.format("\\u%04x", (int) c));
            } else {
                json.append(c);
            }
        }
        return json.append('"').toString();
    }
}
