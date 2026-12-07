package co.edu.univalle.inventario.dto;

import java.util.List;

/**
 * Respuesta paginada de la consulta del historial de movimientos de un artículo (HU_CUTIT_16).
 *
 * @param codigo Código del artículo consultado
 * @param nombre Nombre del artículo consultado
 * @param mensaje mensaje cuando no hay movimientos con los filtros indicados; null en los demás casos
 * @param movimientos movimientos de la página pedida, del más reciente al más antiguo
 * @param pagina número de la página actual, desde 1
 * @param totalPaginas total de páginas de 20 movimientos; 0 si no hay resultados
 */
public record HistorialMovimientosDto(
        String codigo, String nombre, String mensaje, List<MovimientoHistorialDto> movimientos,
        int pagina, int totalPaginas) {
}
