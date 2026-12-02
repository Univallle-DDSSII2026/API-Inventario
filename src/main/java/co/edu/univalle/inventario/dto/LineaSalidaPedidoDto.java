package co.edu.univalle.inventario.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * Línea individual del cuerpo de {@code POST /inventario/salidas/pedidos/productos-terminados} (HU_CUTIT_04).
 *
 * @param codigo código del producto terminado con formato XX-00000
 * @param cantidad unidades entregadas como número entero mayor o igual a 1
 */
public record LineaSalidaPedidoDto(
        @Schema(type = "string", example = "PT-00001") Object codigo,
        @Schema(type = "integer", example = "2")
        @JsonDeserialize(using = RegistrarIngresoFabricacionDto.CantidadDeserializer.class) String cantidad) {
}
