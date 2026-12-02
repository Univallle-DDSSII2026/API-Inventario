package co.edu.univalle.inventario.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.GroupSequence;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de {@code PATCH /inventario/articulos/{codigo}} (View Layer, HU_CUTIT_10, criterios 4 a 8). Las restricciones
 * de Bean Validation se aplican sobre el texto ya ajustado: sin espacios al inicio ni al final y con los espacios
 * repetidos reducidos a uno.
 *
 * @param nombre nuevo nombre del artículo (obligatorio, de 3 a 100 caracteres)
 * @param descripcion nueva descripción (opcional, hasta 500 caracteres); si no se envía se conserva la actual y si se
 *                    envía vacía se borra
 */
@GroupSequence({
    OrdenValidacion.Obligatorio.class,
    OrdenValidacion.Longitud.class,
    OrdenValidacion.Caracteres.class,
    ModificarArticuloDto.class
})
public record ModificarArticuloDto(
        @Schema(example = "Cadena Ripit 5000 reforzada")
        @NotBlank(message = "El campo Nombre es obligatorio", groups = OrdenValidacion.Obligatorio.class)
        @Size(min = 3, max = 100, message = "El Nombre debe tener entre 3 y 100 caracteres",
                groups = OrdenValidacion.Longitud.class)
        @Pattern(regexp = "^[A-Za-zÁÉÍÓÚÜáéíóúüÑñ0-9 .,/()#-]*$",
                message = "El Nombre contiene caracteres no permitidos", groups = OrdenValidacion.Caracteres.class)
        String nombre,

        @Schema(example = "Cadena de 3/8 para motosierra", nullable = true)
        @Size(max = 500, message = "La Descripción no puede superar 500 caracteres",
                groups = OrdenValidacion.Longitud.class)
        @Pattern(regexp = "^[A-Za-zÁÉÍÓÚÜáéíóúüÑñ0-9 .,/()#-]*$",
                message = "La Descripción contiene caracteres no permitidos",
                groups = OrdenValidacion.Caracteres.class)
        String descripcion) {

    /**
     * Ajusta los espacios de los dos campos apenas se crea el DTO, antes de validarlo (criterio 4).
     *
     * @param nombre nombre recibido
     * @param descripcion descripción recibida
     */
    public ModificarArticuloDto {
        nombre = ajustarEspacios(nombre);
        descripcion = ajustarEspacios(descripcion);
    }

    private static String ajustarEspacios(String texto) {
        if (texto == null) {
            return null;
        }
        return texto.strip().replaceAll(" {2,}", " ");
    }
}
