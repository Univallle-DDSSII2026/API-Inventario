package co.edu.univalle.inventario.dto;

/**
 * Confirmación del ingreso por compra de materias primas (HU_CUTIT_15, criterio 10).
 *
 * @param mensaje mensaje de confirmación con la cantidad, el artículo y las existencias actuales
 */
public record IngresoCompraMateriasPrimasRegistradoDto(String mensaje) {
}