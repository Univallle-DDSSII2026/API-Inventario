package co.edu.univalle.inventario.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;

import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.TipoArticulo;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Una fila de la consulta de artículos en stock bajo (View Layer, HU_CUTIT_07, criterio 3).
 *
 * @param codigo código único del artículo (por ejemplo, PT-00001)
 * @param nombre nombre del artículo
 * @param tipo etiqueta del tipo de artículo (por ejemplo, "Materia prima")
 * @param unidadMedida unidad de medida; solo las materias primas la tienen, en los demás tipos es null
 * @param existencias existencias actuales (2 decimales en materias primas y entero en los demás tipos)
 * @param umbralMinimo umbral mínimo configurado
 * @param faltante diferencia entre el umbral mínimo y las existencias actuales
 */
public record ArticuloStockBajoDto(
        @Schema(example = "MP-00001") String codigo,
        @Schema(example = "Acero templado") String nombre,
        @Schema(example = "Materia prima") String tipo,
        @Schema(example = "kg") String unidadMedida,
        BigDecimal existencias,
        BigDecimal umbralMinimo,
        BigDecimal faltante) {

    /**
     * Convierte un artículo en stock bajo en una fila de respuesta con el formato numérico según su tipo.
     * @param articulo entidad del Model cuyas existencias están por debajo del umbral mínimo
     * @return la fila lista para entregar al cliente
     */
    public static ArticuloStockBajoDto de(Articulo articulo) {
        boolean materiaPrima = articulo.getTipo() == TipoArticulo.MATERIA_PRIMA;
        int decimalesExistencias = materiaPrima ? 2 : 0;
        RoundingMode modoExistencias = materiaPrima ? RoundingMode.HALF_UP : RoundingMode.DOWN;
        int decimalesUmbral = articulo.umbralEsEntero() ? 0 : 2;
        BigDecimal existencias = articulo.getExistencias().setScale(decimalesExistencias, modoExistencias);
        BigDecimal umbralMinimo = articulo.getUmbralMinimo().setScale(decimalesUmbral, RoundingMode.HALF_UP);
        BigDecimal faltante = articulo.getUmbralMinimo()
                .subtract(articulo.getExistencias())
                .setScale(decimalesExistencias, modoExistencias);
        return new ArticuloStockBajoDto(
                articulo.getCodigo(),
                articulo.getNombre(),
                articulo.getTipo().getEtiqueta(),
                materiaPrima ? articulo.getUnidadMedida() : null,
                existencias,
                umbralMinimo,
                faltante);
    }
}
