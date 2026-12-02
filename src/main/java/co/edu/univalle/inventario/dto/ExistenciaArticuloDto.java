package co.edu.univalle.inventario.dto;

import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.TipoArticulo;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Una fila de la consulta de existencias (View Layer, HU_CUTIT_02, criterio 4).
 *
 * @param tipo etiqueta del tipo, por ejemplo "Materia prima"
 * @param unidadMedida unidad de medida; solo las materias primas la tienen, en los demás tipos es null
 * @param existencias con 2 decimales en materias primas y como número entero en los demás tipos
 * @param estadoExistencias "Stock bajo" o "Normal"
 */
public record ExistenciaArticuloDto(
        @Schema(example = "MP-00001") String codigo,
        @Schema(example = "Acero templado") String nombre,
        @Schema(example = "Materia prima") String tipo,
        String descripcion,
        @Schema(example = "kg") String unidadMedida,
        BigDecimal existencias,
        BigDecimal umbralMinimo,
        @Schema(example = "Normal") String estadoExistencias) {

    /**
     * Convierte el artículo en una fila de la consulta, con las cifras en el formato que pide la HU.
     * @param articulo entidad del Model
     * @return la fila lista para entregar al cliente
     */
    public static ExistenciaArticuloDto de(Articulo articulo) {
        boolean materiaPrima = articulo.getTipo() == TipoArticulo.MATERIA_PRIMA;
        int decimalesExistencias = materiaPrima ? 2 : 0;
        RoundingMode modoExistencias = materiaPrima ? RoundingMode.HALF_UP : RoundingMode.DOWN;
        int decimalesUmbral = articulo.umbralEsEntero() ? 0 : 2;
        return new ExistenciaArticuloDto(
                articulo.getCodigo(),
                articulo.getNombre(),
                articulo.getTipo().getEtiqueta(),
                articulo.getDescripcion(),
                materiaPrima ? articulo.getUnidadMedida() : null,
                articulo.getExistencias().setScale(decimalesExistencias, modoExistencias),
                articulo.getUmbralMinimo().setScale(decimalesUmbral, RoundingMode.HALF_UP),
                articulo.estadoExistencias().getEtiqueta());
    }
}