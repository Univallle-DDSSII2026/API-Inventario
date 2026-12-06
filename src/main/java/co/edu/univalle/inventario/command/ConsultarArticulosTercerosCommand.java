package co.edu.univalle.inventario.command;

/**
 * Parámetros originales de la consulta de artículos de terceros (HU_09).
 *
 * @param criterio texto de búsqueda recibido, o null si no se envió
 * @param pagina número de página recibido como texto, o null si no se envió
 */
public record ConsultarArticulosTercerosCommand(String criterio, String pagina) {
}
