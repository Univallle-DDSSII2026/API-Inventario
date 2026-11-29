package co.edu.univalle.inventario.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * Cuerpo de {@code POST /inventario/ingresos/compras/materias-primas} (HU_CUTIT_15).
 * Conserva los valores JSON hasta que el validador los compruebe campo por campo.
 *
 * @param codigo código de la materia prima
 * @param cantidad unidades compradas: entero si la unidad de medida es "und", o con máximo 2 decimales
 * @param fecha fecha de compra en formato DD/MM/AAAA
 * @param numeroFactura número de factura u orden de compra (1 a 30 caracteres)
 * @param proveedor nombre del proveedor (1 a 100 caracteres)
 * @param costoUnitario costo unitario en COP mayor que 0 y con máximo 2 decimales
 */
public record RegistrarIngresoCompraMateriasPrimasDto(
        @Schema(type = "string", example = "MP-00001") Object codigo,
        @Schema(type = "number", example = "12.5")
        @JsonDeserialize(using = RegistrarIngresoFabricacionDto.CantidadDeserializer.class) String cantidad,
        @Schema(type = "string", example = "24/11/2026") Object fecha,
        @Schema(type = "string", maxLength = 30, example = "FAC-2026-001") Object numeroFactura,
        @Schema(type = "string", maxLength = 100, example = "Aceros del Valle S.A.") Object proveedor,
        @Schema(type = "number", example = "8500.50")
        @JsonDeserialize(using = RegistrarIngresoFabricacionDto.CantidadDeserializer.class) String costoUnitario) {
}