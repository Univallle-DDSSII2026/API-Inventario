package co.edu.univalle.inventario.dto;

import co.edu.univalle.inventario.model.Articulo;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Una fila del listado de materias primas (View Layer, HU_CUTIT_08, criterio 2).
 *
 * @param codigo código de la materia prima
 * @param nombre nombre de la materia prima
 * @param descripcion descripción, o null si no tiene
 * @param unidadMedida unidad de medida (und, g, kg, mL, L o m)
 * @param existencias existencias con 2 decimales, también si la unidad es "und"
 * @param estadoExistencias "Stock bajo" o "Normal"
 */
public record ExistenciaMateriaPrimaDto(
        @Schema(example = "MP-00001") String codigo,
        @Schema(example = "Acero templado") String nombre,
        String descripcion,
        @Schema(example = "kg") String unidadMedida,
        @Schema(example = "50.00") BigDecimal existencias,
        @Schema(example = "Normal") String estadoExistencias) {

    /**
     * Convierte la materia prima en una fila del listado, con las existencias en el formato que pide la HU.
     * @param articulo entidad del Model, de Tipo "Materia prima"
     * @return la fila lista para entregar al cliente
     */
    public static ExistenciaMateriaPrimaDto de(Articulo articulo) {
        return new ExistenciaMateriaPrimaDto(
                articulo.getCodigo(),
                articulo.getNombre(),
                articulo.getDescripcion(),
                articulo.getUnidadMedida(),
                articulo.getExistencias().setScale(2, RoundingMode.HALF_UP),
                articulo.estadoExistencias().getEtiqueta());
    }
}