package co.edu.univalle.inventario.dto;

import java.util.List;

/**
 * Respuesta de la consulta de artículos en stock bajo (View Layer, HU_CUTIT_07, criterios 4 y 6).
 *
 * @param mensaje "No hay artículos con existencias por debajo de su umbral mínimo" si no hay resultados; null en los
 *        demás casos
 * @param articulos artículos en stock bajo de la página pedida, ordenados por faltante descendente y nombre
 *        ascendente
 * @param pagina número de la página actual, desde 1
 * @param totalPaginas total de páginas de 20 artículos; 0 si no hay resultados
 */
public record ConsultaStockBajoDto(
        String mensaje, List<ArticuloStockBajoDto> articulos, int pagina, int totalPaginas) {
}
