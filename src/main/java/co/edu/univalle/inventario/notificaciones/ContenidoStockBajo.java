package co.edu.univalle.inventario.notificaciones;

import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.Movimiento;
import co.edu.univalle.inventario.model.TipoArticulo;
import java.math.BigDecimal;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Contenido de la notificación de stock bajo (HU_CUTIT_17, criterio 2): los datos del artículo, la salida que lo
 * dejó por debajo de su umbral y el mensaje para el supervisor de producción.
 *
 * @param codigo código del artículo
 * @param nombre nombre del artículo
 * @param tipo tipo del artículo (por ejemplo, "Materia prima")
 * @param unidadMedida unidad de medida; solo las materias primas la tienen, en los demás tipos es null
 * @param existencias existencias después de la salida
 * @param umbralMinimo umbral mínimo del artículo
 * @param faltante umbral mínimo menos existencias
 * @param origen origen de la salida: "Pedido" o "Fabricación"
 * @param referencia referencia del pedido o de la fabricación
 * @param fechaHora fecha y hora en que se registró la salida (hora de Bogotá)
 */
public record ContenidoStockBajo(String codigo, String nombre, String tipo, String unidadMedida,
                                 BigDecimal existencias, BigDecimal umbralMinimo, BigDecimal faltante,
                                 String origen, String referencia, String fechaHora) {

    /** Rol al que va dirigida la notificación (criterio 1). */
    static final String ROL_DESTINO = "Supervisor de producción";

    private static final ZoneId ZONA_INVENTARIO = ZoneId.of("America/Bogota");
    private static final DateTimeFormatter FORMATO_FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    /**
     * Arma el contenido con las existencias que el artículo tiene justo después de la salida.
     *
     * @param articulo artículo con las existencias ya descontadas
     * @param salida movimiento de salida que lo dejó en stock bajo
     * @return el contenido listo para guardarse y enviarse
     */
    public static ContenidoStockBajo desde(Articulo articulo, Movimiento salida) {
        String unidad = articulo.getTipo() == TipoArticulo.MATERIA_PRIMA ? articulo.getUnidadMedida() : null;
        BigDecimal faltante = articulo.getUmbralMinimo().subtract(articulo.getExistencias());
        return new ContenidoStockBajo(articulo.getCodigo(), articulo.getNombre(), articulo.getTipo().getEtiqueta(),
                unidad, articulo.getExistencias(), articulo.getUmbralMinimo(), faltante, salida.getOrigen(),
                salida.getReferencia(), FORMATO_FECHA_HORA.format(salida.getFechaRegistro().atZone(ZONA_INVENTARIO)));
    }

    /**
     * Mensaje de la notificación, con el formato exacto del criterio 2.
     *
     * @return "Stock bajo: el artículo [Código] – [Nombre] quedó con [Existencias] y su umbral mínimo es
     *         [Umbral mínimo]. Faltante: [Faltante]"
     */
    public String mensaje() {
        return "Stock bajo: el artículo %s – %s quedó con %s y su umbral mínimo es %s. Faltante: %s"
                .formatted(codigo, nombre, numero(existencias), numero(umbralMinimo), numero(faltante));
    }

    /**
     * Contenido en JSON, tal como se guarda en la notificación.
     *
     * @return el JSON con el rol destino, los campos del criterio 2 y el mensaje
     */
    public String aJson() {
        StringBuilder json = new StringBuilder("{");
        json.append("\"rolDestino\":").append(NotificacionStock.texto(ROL_DESTINO));
        json.append(",\"codigo\":").append(NotificacionStock.texto(codigo));
        json.append(",\"nombre\":").append(NotificacionStock.texto(nombre));
        json.append(",\"tipo\":").append(NotificacionStock.texto(tipo));
        if (unidadMedida != null) {
            json.append(",\"unidadMedida\":").append(NotificacionStock.texto(unidadMedida));
        }
        json.append(",\"existencias\":").append(numero(existencias));
        json.append(",\"umbralMinimo\":").append(numero(umbralMinimo));
        json.append(",\"faltante\":").append(numero(faltante));
        json.append(",\"origenSalida\":").append(NotificacionStock.texto(origen));
        json.append(",\"referencia\":").append(NotificacionStock.texto(referencia));
        json.append(",\"fechaHoraSalida\":").append(NotificacionStock.texto(fechaHora));
        json.append(",\"mensaje\":").append(NotificacionStock.texto(mensaje()));
        return json.append('}').toString();
    }

    /** Número sin ceros a la derecha ni notación científica: 61,50 se muestra 61.5 y 10,00 se muestra 10. */
    private static String numero(BigDecimal valor) {
        return valor.signum() == 0 ? "0" : valor.stripTrailingZeros().toPlainString();
    }
}
