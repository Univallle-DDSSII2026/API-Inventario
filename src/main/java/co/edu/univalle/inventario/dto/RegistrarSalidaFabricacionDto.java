package co.edu.univalle.inventario.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Cuerpo de {@code POST /inventario/salidas/fabricacion} (HU_CUTIT_12).
 * Conserva los valores JSON hasta que el validador los compruebe campo por campo.
 *
 * @param referenciaFabricacion referencia de fabricación (1 a 30 caracteres)
 * @param fecha fecha de la salida en formato DD/MM/AAAA
 * @param lineas tabla de 1 a 50 líneas con código y cantidad
 */
public record RegistrarSalidaFabricacionDto(
        @Schema(type = "string", maxLength = 30, example = "OF-2026-001") Object referenciaFabricacion,
        @Schema(type = "string", example = "01/12/2026") Object fecha,
        @Schema(description = "Lista de 1 a 50 líneas de materias primas o artículos de terceros")
        List<LineaSalidaFabricacionDto> lineas) {
}