package co.edu.univalle.inventario.validator;

import co.edu.univalle.inventario.exception.SolicitudInvalidaException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Validator de la Logic Layer: comprueba los parámetros de la consulta del historial de movimientos de un artículo
 * (HU_CUTIT_16). El código y la página reutilizan las reglas que ya existen en otros validators.
 */
@Component
@RequiredArgsConstructor
public class ConsultaMovimientosValidator {

    private static final Pattern FORMATO_FECHA = Pattern.compile("[0-9]{2}/[0-9]{2}/[0-9]{4}");
    private static final DateTimeFormatter FECHA_ESTRICTA = DateTimeFormatter.ofPattern("dd/MM/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final Set<String> TIPOS_MOVIMIENTO = Set.of("Ingreso", "Salida");

    private final ArticuloValidator articuloValidator;
    private final ConsultaExistenciasValidator consultaExistenciasValidator;

    /**
     * Criterios 2 y 3: el Código del artículo es obligatorio y debe tener el formato XX-00000.
     *
     * @param valor Código del artículo recibido, o null si no se envió
     * @return el código sin espacios al inicio ni al final
     * @throws SolicitudInvalidaException si está vacío o no tiene el formato XX-00000
     */
    public String validarCodigo(String valor) {
        articuloValidator.validarCodigoObligatorio(valor);
        String codigo = valor.strip();
        articuloValidator.validarFormatoCodigo(codigo);
        return codigo;
    }

    /**
     * Criterio 4: una fecha opcional debe ser real y tener el formato DD/MM/AAAA.
     *
     * @param valor fecha recibida, o null si no se envió
     * @param campo nombre del campo para el mensaje de error ("Fecha desde" o "Fecha hasta")
     * @return la fecha, o null si no se envió o llegó vacía (no se filtra por ese extremo)
     * @throws SolicitudInvalidaException si no tiene el formato DD/MM/AAAA o no es una fecha real
     */
    public LocalDate validarFecha(String valor, String campo) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String texto = valor.strip();
        String mensaje = "El campo %s no tiene el formato DD/MM/AAAA".formatted(campo);
        if (!FORMATO_FECHA.matcher(texto).matches()) {
            throw new SolicitudInvalidaException(mensaje);
        }
        LocalDate fecha;
        try {
            fecha = LocalDate.parse(texto, FECHA_ESTRICTA);
        } catch (DateTimeParseException excepcion) {
            throw new SolicitudInvalidaException(mensaje);
        }
        if (fecha.getYear() == 0) {
            throw new SolicitudInvalidaException(mensaje);
        }
        return fecha;
    }

    /**
     * Criterio 5: si se enviaron las dos fechas, la Fecha desde no puede ser posterior a la Fecha hasta.
     *
     * @param desde Fecha desde ya validada, o null
     * @param hasta Fecha hasta ya validada, o null
     * @throws SolicitudInvalidaException si desde es posterior a hasta
     */
    public void validarRango(LocalDate desde, LocalDate hasta) {
        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new SolicitudInvalidaException("La Fecha desde no puede ser posterior a la Fecha hasta");
        }
    }

    /**
     * Criterio 11: el Tipo de movimiento opcional solo puede ser "Ingreso" o "Salida".
     *
     * @param valor tipo recibido, o null si no se envió
     * @return el tipo sin espacios en los extremos, o null para incluir ambos tipos
     * @throws SolicitudInvalidaException si el valor no es "Ingreso" ni "Salida"
     */
    public String validarTipoMovimiento(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String tipo = valor.strip();
        if (!TIPOS_MOVIMIENTO.contains(tipo)) {
            throw new SolicitudInvalidaException("El Tipo de movimiento %s no es válido".formatted(tipo));
        }
        return tipo;
    }

    /**
     * Criterio 7: aplica la misma convención de páginas que la consulta de existencias.
     *
     * @param valor número de página recibido como texto, o null si no se envió
     * @return número de página, desde 1
     */
    public int validarPagina(String valor) {
        return consultaExistenciasValidator.validarPagina(valor);
    }
}
