package co.edu.univalle.inventario.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Cuerpo de {@code POST /inventario/salidas/pedidos/productos-terminados} (HU_CUTIT_04).
 * Conserva los valores JSON hasta que el validador los compruebe campo por campo.
 *
 * @param referenciaPedido referencia del pedido o backorder (1 a 30 caracteres)
 * @param fecha fecha de la salida en formato DD/MM/AAAA
 * @param lineas tabla de 1 a 50 líneas con código y cantidad
 */
public record RegistrarSalidaPedidoDto(
        @Schema(type = "string", maxLength = 30, example = "PED-2026-001") Object referenciaPedido,
        @Schema(type = "string", example = "01/12/2026") Object fecha,
        @Schema(description = "Lista de 1 a 50 líneas de productos terminados") List<LineaSalidaPedidoDto> lineas) {
}
