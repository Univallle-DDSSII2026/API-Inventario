package co.edu.univalle.inventario.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * Cuerpo de la salida por pedido de artículos de terceros.
 *
 * @param referenciaPedido referencia del pedido de 1 a 30 caracteres
 * @param fecha fecha de la salida en formato DD/MM/AAAA
 * @param lineas líneas presentes en la solicitud final
 */
public record RegistrarSalidaPedidoArticulosTercerosDto(
        @Schema(type = "string", minLength = 1, maxLength = 30, example = "PED-2026-001") Object referenciaPedido,
        @Schema(type = "string", description = "DD/MM/AAAA. Use una fecha de hoy o de los últimos 30 días en Bogotá.",
                example = "02/12/2026") Object fecha,
        @ArraySchema(minItems = 1, maxItems = 50, arraySchema = @Schema(
                description = "Líneas de artículos de terceros. Edite este arreglo antes de enviar la solicitud."))
        List<Linea> lineas) {

    /**
     * Datos de una línea del pedido.
     *
     * @param codigo código del artículo
     * @param cantidad unidades entregadas
     */
    public record Linea(
            @Schema(type = "string", pattern = "^(MP|PT|AT)-[0-9]{5}$", example = "AT-00001",
                    description = "Código XX-00000. El registro solo acepta artículos de terceros.") Object codigo,
            @Schema(type = "integer", minimum = "1", example = "2")
            @JsonDeserialize(using = RegistrarIngresoFabricacionDto.CantidadDeserializer.class) String cantidad) {
    }
}
