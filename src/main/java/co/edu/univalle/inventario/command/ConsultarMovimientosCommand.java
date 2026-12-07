package co.edu.univalle.inventario.command;

/**
 * Parámetros originales de la consulta del historial de movimientos de un artículo (HU_CUTIT_16). Todo viaja como
 * texto para que el Validator pueda responder con el mensaje exacto de cada criterio.
 *
 * @param codigo Código del artículo recibido en la ruta
 * @param fechaDesde Fecha desde en formato DD/MM/AAAA, o null si no se envió
 * @param fechaHasta Fecha hasta en formato DD/MM/AAAA, o null si no se envió
 * @param tipoMovimiento "Ingreso" o "Salida", o null para incluir ambos tipos
 * @param pagina número de página recibido como texto, o null si no se envió
 */
public record ConsultarMovimientosCommand(
        String codigo, String fechaDesde, String fechaHasta, String tipoMovimiento, String pagina) {
}
