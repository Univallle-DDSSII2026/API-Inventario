package co.edu.univalle.inventario.command;

/**
 * Datos que la Logic Layer necesita para consultar las existencias de un artículo (HU_CUTIT_02). Lo crea el
 * controlador a partir de los parámetros de la consulta, tal como llegaron.
 *
 * @param criterio Nombre o código recibido, o null si no se envió
 * @param pagina número de página recibido como texto, o null si no se envió
 */
public record ConsultarExistenciasCommand(String criterio, String pagina) {
}