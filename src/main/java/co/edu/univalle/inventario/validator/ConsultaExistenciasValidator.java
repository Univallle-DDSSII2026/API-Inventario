package co.edu.univalle.inventario.validator;

import co.edu.univalle.inventario.exception.SolicitudInvalidaException;
import java.math.BigInteger;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Validator de la Logic Layer: comprueba el criterio de búsqueda y la página de la consulta de existencias
 * (HU_CUTIT_02).
 */
@Component
public class ConsultaExistenciasValidator {

    /** Página máxima aceptada: con 20 artículos por página mantiene el desplazamiento dentro de un entero. */
    static final int MAX_PAGINA = 100_000_000;

    private static final int MAX_CARACTERES = 100;
    private static final Pattern CARACTERES_PERMITIDOS = Pattern.compile("^[A-Za-zÁÉÍÓÚÜáéíóúüÑñ0-9 .,/()#-]*$");

    /**
     * Criterios 2 y 3: el criterio es obligatorio, no supera 100 caracteres y solo usa los caracteres permitidos.
     *
     * @param valor Nombre o código recibido, o null si no se envió
     * @return el criterio sin espacios al inicio ni al final, listo para buscar
     * @throws SolicitudInvalidaException si está vacío, es muy largo o tiene caracteres no permitidos
     */
    public String validarCriterio(String valor) {
        String criterio = valor == null ? "" : valor.strip();
        if (criterio.isEmpty()) {
            throw new SolicitudInvalidaException("Ingrese el nombre o el código del artículo");
        }
        if (criterio.codePointCount(0, criterio.length()) > MAX_CARACTERES) {
            throw new SolicitudInvalidaException("El criterio de búsqueda no puede superar 100 caracteres");
        }
        if (!CARACTERES_PERMITIDOS.matcher(criterio).matches()) {
            throw new SolicitudInvalidaException("El criterio de búsqueda contiene caracteres no permitidos");
        }
        return criterio;
    }

    /**
     * Interpreta la página pedida (criterio 5). La HU no define mensajes para ella: si falta o no es un número
     * positivo se usa la primera, y una página mayor que el máximo se limita a este.
     *
     * @param valor número de página recibido como texto, o null si no se envió
     * @return número de página, desde 1
     */
    public int validarPagina(String valor) {
        if (valor == null) {
            return 1;
        }
        try {
            BigInteger pagina = new BigInteger(valor.strip());
            if (pagina.signum() <= 0) {
                return 1;
            }
            return pagina.min(BigInteger.valueOf(MAX_PAGINA)).intValue();
        } catch (NumberFormatException excepcion) {
            return 1;
        }
    }
}