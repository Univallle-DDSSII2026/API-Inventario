package co.edu.univalle.inventario.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * Línea individual del cuerpo de {@code POST /inventario/salidas/fabricacion} (HU_CUTIT_12).
 *
 * @param codigo código de la materia prima o del artículo de terceros con formato XX-00000
 * @param cantidad cantidad consumida: entera, o con máximo 2 decimales en materias primas que no son "und"
 */
public record LineaSalidaFabricacionDto(
        @Schema(type = "string", example = "MP-00001") Object codigo,
        @Schema(type = "number", example = "2.5")
        @JsonDeserialize(using = RegistrarIngresoFabricacionDto.CantidadDeserializer.class) String cantidad) {
}