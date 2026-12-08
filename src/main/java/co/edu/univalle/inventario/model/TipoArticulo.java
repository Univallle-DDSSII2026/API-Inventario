package co.edu.univalle.inventario.model;

import java.util.Arrays;
import java.util.Optional;

import lombok.Getter;

/**
 * Tipos de artículo gestionados en Inventario.
 */
@Getter
public enum TipoArticulo {
    MATERIA_PRIMA("MP", "Materia prima"),
    PRODUCTO_TERMINADO("PT", "Producto terminado"),
    ARTICULO_TERCEROS("AT", "Artículo de terceros");

    /** Prefijo del código de los artículos de este tipo (por ejemplo, PT) y clave de su consecutivo. */
    private final String prefijo;

    /** Nombre del tipo tal como aparece en los mensajes de la API (por ejemplo, "Producto terminado"). */
    private final String etiqueta;

    TipoArticulo(String prefijo, String etiqueta) {
        this.prefijo = prefijo;
        this.etiqueta = etiqueta;
    }

    /**
     * Busca un tipo de artículo por su etiqueta exacta (por ejemplo, "Materia prima").
     * @param etiqueta texto de la etiqueta recibida
     * @return el tipo correspondiente, o vacío si no coincide con ninguno
     */
    public static Optional<TipoArticulo> porEtiqueta(String etiqueta) {
        return Arrays.stream(values())
                .filter(tipo -> tipo.etiqueta.equals(etiqueta))
                .findFirst();
    }
}
