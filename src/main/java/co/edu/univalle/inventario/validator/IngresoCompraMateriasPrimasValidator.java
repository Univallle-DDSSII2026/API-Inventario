package co.edu.univalle.inventario.validator;

import co.edu.univalle.inventario.exception.SolicitudInvalidaException;
import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.TipoArticulo;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Validator de la Logic Layer con las reglas propias del ingreso por compra de materias primas (HU_CUTIT_15): el tipo
 * del artículo y la Cantidad según su Unidad de medida. El resto de las validaciones de una compra (campos
 * obligatorios, código, fecha, factura, proveedor y costo) las reutiliza del IngresoCompraTercerosValidator.
 */
@Component
@RequiredArgsConstructor
public class IngresoCompraMateriasPrimasValidator {

    private static final String UNIDAD_ENTERA = "und";
    private static final int MAX_DECIMALES_CANTIDAD = 2;
    private static final BigDecimal CANTIDAD_MINIMA = new BigDecimal("0.01");

    private final IngresoCompraTercerosValidator compraValidator;

    /**
     * Exige que el artículo existente sea una materia prima (criterio 3).
     *
     * @param articulo artículo consultado en base de datos
     * @throws SolicitudInvalidaException si el artículo no es una materia prima
     */
    public void validarTipo(Articulo articulo) {
        if (articulo.getTipo() != TipoArticulo.MATERIA_PRIMA) {
            throw new SolicitudInvalidaException(
                    "El artículo %s no es una materia prima".formatted(articulo.getCodigo()));
        }
    }

    /**
     * Valida la Cantidad según la Unidad de medida del artículo (criterios 4 a 6): entera y mayor o igual a 1 si es
     * "und"; con máximo 2 decimales y mayor o igual a 0,01 en las demás unidades.
     *
     * @param articulo materia prima que recibe el ingreso
     * @param valor cantidad recibida como texto
     * @return cantidad validada de precisión exacta
     * @throws SolicitudInvalidaException si la Cantidad no es numérica o no cumple la regla de su unidad
     */
    public BigDecimal validarCantidad(Articulo articulo, String valor) {
        if (UNIDAD_ENTERA.equals(articulo.getUnidadMedida())) {
            return compraValidator.validarCantidad(valor);
        }
        BigDecimal cantidad;
        try {
            cantidad = new BigDecimal(valor.strip());
        } catch (NumberFormatException excepcion) {
            throw new SolicitudInvalidaException("La Cantidad debe ser un valor numérico");
        }
        if (cantidad.scale() > 0) {
            cantidad = cantidad.stripTrailingZeros();
        }
        if (cantidad.scale() > MAX_DECIMALES_CANTIDAD) {
            throw new SolicitudInvalidaException("La Cantidad admite máximo 2 decimales");
        }
        if (cantidad.compareTo(CANTIDAD_MINIMA) < 0) {
            throw new SolicitudInvalidaException("La Cantidad debe ser mayor o igual a 0,01");
        }
        return cantidad;
    }
}