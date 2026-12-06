package co.edu.univalle.inventario.dto;

import java.util.List;

/**
 * Respuesta paginada de la consulta de artículos de terceros (HU_09).
 *
 * @param mensaje mensaje cuando no hay terceros o no hay coincidencias; null en los demás casos
 * @param articulos artículos de la página pedida, ordenados por nombre
 * @param pagina número de la página actual, desde 1
 * @param totalPaginas total de páginas de 20 artículos; 0 si no hay resultados
 */
public record ConsultaArticulosTercerosDto(
        String mensaje, List<ExistenciaArticuloTercerosDto> articulos, int pagina, int totalPaginas) {
}
