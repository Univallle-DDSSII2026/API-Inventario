package co.edu.univalle.inventario.validator;

import co.edu.univalle.inventario.exception.SolicitudInvalidaException;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Valida los parámetros de la consulta de artículos de terceros (HU_09). */
@Component
@RequiredArgsConstructor
public class ConsultaArticulosTercerosValidator {

    private static final int MAX_CARACTERES = 100;
    private static final Pattern CARACTERES_PERMITIDOS = Pattern.compile("^[A-Za-zÁÉÍÓÚÜáéíóúüÑñ0-9 .,/()#-]*$");

    private final ConsultaExistenciasValidator consultaExistenciasValidator;

    /**
     * Valida el texto original antes de recortar los espacios externos.
     * @param valor texto de búsqueda recibido, o null si no se envió
     * @return el criterio recortado, o null si corresponde listar todos los artículos del tipo
     * @throws SolicitudInvalidaException si supera el límite o contiene caracteres no permitidos
     */
    public String validarCriterio(String valor) {
        if (valor == null) {
            return null;
        }
        if (valor.codePointCount(0, valor.length()) > MAX_CARACTERES) {
            throw new SolicitudInvalidaException("El criterio de búsqueda no puede superar 100 caracteres");
        }
        if (!CARACTERES_PERMITIDOS.matcher(valor).matches()) {
            throw new SolicitudInvalidaException("El criterio de búsqueda contiene caracteres no permitidos");
        }
        String criterio = valor.strip();
        return criterio.isEmpty() ? null : criterio;
    }

    /**
     * Aplica la convención de paginación de la consulta de existencias.
     * @param valor número de página recibido como texto, o null si no se envió
     * @return número de página normalizado, desde 1
     */
    public int validarPagina(String valor) {
        return consultaExistenciasValidator.validarPagina(valor);
    }
}
