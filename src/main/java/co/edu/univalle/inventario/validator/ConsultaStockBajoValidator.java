package co.edu.univalle.inventario.validator;

import co.edu.univalle.inventario.exception.SolicitudInvalidaException;
import co.edu.univalle.inventario.model.TipoArticulo;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Validator de la Logic Layer: valida los filtros y la página de la consulta de stock bajo (HU_CUTIT_07).
 */
@Component
@RequiredArgsConstructor
public class ConsultaStockBajoValidator {

    private final ConsultaExistenciasValidator consultaExistenciasValidator;

    /**
     * Criterios 1, 5 y 7: valida los tipos de artículo recibidos. Si no se envía ninguno, incluye los tres tipos;
     * si alguno no corresponde a una etiqueta válida, rechaza la solicitud sin ejecutar la consulta.
     *
     * @param tiposRecibidos valores recibidos en el filtro Tipo de artículo, o null si no se envió
     * @return conjunto no vacío de tipos válidos a consultar
     * @throws SolicitudInvalidaException si algún valor no corresponde a un tipo de artículo válido
     */
    public Set<TipoArticulo> validarTipos(List<String> tiposRecibidos) {
        if (tiposRecibidos == null || tiposRecibidos.isEmpty()) {
            return EnumSet.allOf(TipoArticulo.class);
        }
        Set<TipoArticulo> tiposValidos = EnumSet.noneOf(TipoArticulo.class);
        for (String valor : tiposRecibidos) {
            String texto = valor == null ? "" : valor;
            TipoArticulo tipo = TipoArticulo.porEtiqueta(texto)
                    .orElseThrow(() -> new SolicitudInvalidaException(
                            "El Tipo de artículo " + texto + " no es válido"));
            tiposValidos.add(tipo);
        }
        return tiposValidos;
    }

    /**
     * Valida el número de página reutilizando las reglas de paginación de existencias (criterio 4).
     *
     * @param pagina número de página recibido como texto, o null si no se envió
     * @return número de página, desde 1
     */
    public int validarPagina(String pagina) {
        return consultaExistenciasValidator.validarPagina(pagina);
    }
}
