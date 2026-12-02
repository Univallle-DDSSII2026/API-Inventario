package co.edu.univalle.inventario.command;

/**
 * Datos que la Logic Layer necesita para modificar un artículo (HU_CUTIT_10). Lo crea el controlador a partir de la
 * ruta y del DTO.
 *
 * @param codigo Código del artículo recibido en la ruta
 * @param nombre nuevo Nombre, ya con los espacios ajustados
 * @param descripcion nueva Descripción ya ajustada; null si no se envió (se conserva la actual) y vacía si se envió
 *                    vacía (se borra)
 */
public record ModificarArticuloCommand(String codigo, String nombre, String descripcion) {
}
