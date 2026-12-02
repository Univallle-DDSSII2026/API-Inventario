package co.edu.univalle.inventario.dto;

import java.util.List;

/**
 * Respuesta de la consulta de existencias (View Layer, HU_CUTIT_02, criterios 5 y 6).
 *
 * @param mensaje "No se encontraron artículos con el nombre o código [texto]" si nada coincide; null en los demás casos
 * @param articulos artículos de la página pedida, ordenados por Nombre; vacío si nada coincide
 * @param pagina número de la página actual, desde 1
 * @param totalPaginas total de páginas de 20 artículos; 0 si nada coincide
 */
public record ConsultaExistenciasDto(
        String mensaje, List<ExistenciaArticuloDto> articulos, int pagina, int totalPaginas) {
}