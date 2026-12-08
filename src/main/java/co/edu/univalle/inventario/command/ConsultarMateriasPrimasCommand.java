package co.edu.univalle.inventario.command;

/**
 * Datos que la Logic Layer necesita para consultar el listado de materias primas (HU_CUTIT_08). Lo crea el
 * controlador a partir de los parámetros de la consulta, tal como llegaron.
 *
 * @param buscar texto de búsqueda recibido, o null si no se envió
 * @param pagina número de página recibido como texto, o null si no se envió
 */
public record ConsultarMateriasPrimasCommand(String buscar, String pagina) {
}