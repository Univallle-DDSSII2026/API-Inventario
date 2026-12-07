package co.edu.univalle.inventario.command;

import java.util.List;

/**
 * Datos que la Logic Layer necesita para consultar artículos en stock bajo (HU_CUTIT_07). Lo crea el controlador a
 * partir de los parámetros de la consulta, tal como llegaron.
 *
 * @param tipos valores recibidos en el filtro Tipo de artículo, o null si no se envió
 * @param pagina número de página recibido como texto, o null si no se envió
 */
public record ConsultarStockBajoCommand(List<String> tipos, String pagina) {
}
