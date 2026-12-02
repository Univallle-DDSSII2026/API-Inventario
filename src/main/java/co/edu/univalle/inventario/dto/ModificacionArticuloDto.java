package co.edu.univalle.inventario.dto;

import co.edu.univalle.inventario.model.Articulo;

/**
 * Respuesta de una modificación exitosa (View Layer): el mensaje del criterio 10 y el artículo modificado.
 *
 * @param mensaje mensaje de confirmación
 * @param articulo artículo con el nuevo Nombre; las Existencias no cambian
 */
public record ModificacionArticuloDto(String mensaje, ArticuloDto articulo) {

    /**
     * Arma la respuesta del criterio 10 de HU_CUTIT_10.
     *
     * @param articulo artículo ya modificado
     * @return la respuesta con el mensaje "Se modificó el artículo [Código] – [Nombre]"
     */
    public static ModificacionArticuloDto de(Articulo articulo) {
        String mensaje = "Se modificó el artículo %s – %s".formatted(articulo.getCodigo(), articulo.getNombre());
        return new ModificacionArticuloDto(mensaje, ArticuloDto.de(articulo));
    }
}
