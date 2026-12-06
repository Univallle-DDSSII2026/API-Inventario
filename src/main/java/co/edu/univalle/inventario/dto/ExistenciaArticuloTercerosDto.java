package co.edu.univalle.inventario.dto;

import co.edu.univalle.inventario.model.Articulo;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Una fila de la consulta de artículos de terceros (HU_09, criterio 2).
 *
 * @param codigo código del artículo
 * @param nombre nombre del artículo
 * @param descripcion descripción del artículo, o null si no tiene
 * @param existencias existencias representadas como número entero
 * @param estadoExistencias "Stock bajo" o "Normal"
 */
public record ExistenciaArticuloTercerosDto(
        @Schema(example = "AT-00001") String codigo,
        @Schema(example = "Motosierra Stihl MS-251") String nombre,
        String descripcion,
        @Schema(types = "integer", example = "18") BigDecimal existencias,
        @Schema(example = "Normal") String estadoExistencias) {

    /**
     * Convierte el artículo en una fila del listado de terceros.
     * @param articulo entidad del Model
     * @return la fila lista para entregar al cliente
     */
    public static ExistenciaArticuloTercerosDto de(Articulo articulo) {
        return new ExistenciaArticuloTercerosDto(
                articulo.getCodigo(),
                articulo.getNombre(),
                articulo.getDescripcion(),
                articulo.getExistencias().setScale(0, RoundingMode.DOWN),
                articulo.estadoExistencias().getEtiqueta());
    }
}
