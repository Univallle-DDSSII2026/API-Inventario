package co.edu.univalle.inventario.validator;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Component;

import co.edu.univalle.inventario.exception.SolicitudInvalidaException;
import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.TipoArticulo;
import lombok.RequiredArgsConstructor;

/**
 * Valida la cabecera, los límites de líneas y cada línea de una salida por pedido de productos terminados
 * (HU_CUTIT_04).
 */
@Component
@RequiredArgsConstructor
public class SalidaPedidoProductosTerminadosValidator {

    private static final int MAX_LONGITUD_REFERENCIA = 30;
    private static final int MAX_LINEAS = 50;

    private final IngresoFabricacionValidator ingresoFabricacionValidator;

    /**
     * Comprueba que los campos obligatorios de la cabecera estén presentes y no vacíos (criterio 3).
     *
     * @param referenciaPedido referencia del pedido o backorder recibida
     * @param fecha fecha recibida
     */
    public void validarObligatoriosCabecera(Object referenciaPedido, Object fecha) {
        exigirCampo(referenciaPedido, "Referencia del pedido");
        exigirCampo(fecha, "Fecha");
    }

    /**
     * Valida la referencia del pedido: obligatoria, texto y máximo 30 caracteres (criterios 3 y 5).
     *
     * @param valor referencia del pedido recibida
     * @return texto validado sin alteraciones
     */
    public String validarReferenciaPedido(Object valor) {
        exigirCampo(valor, "Referencia del pedido");
        if (!(valor instanceof String referencia)) {
            throw new SolicitudInvalidaException("El campo Referencia del pedido debe ser texto");
        }
        if (referencia.codePointCount(0, referencia.length()) > MAX_LONGITUD_REFERENCIA) {
            throw new SolicitudInvalidaException("El campo Referencia del pedido no puede superar 30 caracteres");
        }
        return referencia;
    }

    /**
     * Valida una fecha real en formato DD/MM/AAAA dentro de los últimos 30 días (criterios 3 y 4).
     *
     * @param valor fecha recibida
     * @param hoy fecha actual en la zona horaria del inventario
     * @return fecha validada
     */
    public LocalDate validarFecha(Object valor, LocalDate hoy) {
        return ingresoFabricacionValidator.validarFecha(valor, hoy);
    }

    /**
     * Valida que la solicitud contenga entre 1 y 50 líneas (criterio 6).
     *
     * @param lineas lista de líneas recibida
     */
    public void validarCantidadLineas(List<?> lineas) {
        if (lineas == null || lineas.isEmpty()) {
            throw new SolicitudInvalidaException("Debe incluir al menos un artículo");
        }
        if (lineas.size() > MAX_LINEAS) {
            throw new SolicitudInvalidaException("La solicitud supera el máximo de 50 líneas");
        }
    }

    /**
     * Comprueba que los campos obligatorios de una línea estén presentes y no vacíos (criterio 7.1).
     *
     * @param numeroLinea posición de la línea empezando en 1
     * @param codigo código del artículo recibido en la línea
     * @param cantidad cantidad recibida como texto en la línea
     */
    public void validarObligatoriosLinea(int numeroLinea, Object codigo, String cantidad) {
        exigirCampoLinea(numeroLinea, codigo, "Código del artículo");
        exigirCampoLinea(numeroLinea, cantidad, "Cantidad");
    }

    /**
     * Valida el código obligatorio y su formato XX-00000 en una línea (criterios 7.1 y 7.2).
     *
     * @param numeroLinea posición de la línea empezando en 1
     * @param valor código recibido
     * @return código normalizado sin espacios en los extremos
     */
    public String validarCodigoLinea(int numeroLinea, Object valor) {
        try {
            return ingresoFabricacionValidator.validarCodigo(valor);
        } catch (SolicitudInvalidaException excepcion) {
            throw new SolicitudInvalidaException(formatearErrorLinea(numeroLinea, excepcion.getMessage()));
        }
    }

    /**
     * Exige que el artículo exista en inventario para la línea evaluada (criterio 7.2).
     *
     * @param numeroLinea posición de la línea empezando en 1
     * @param codigo código consultado
     * @param articulo artículo encontrado, o null si no existe
     * @return el artículo existente
     */
    public Articulo exigirArticuloExistente(int numeroLinea, String codigo, Articulo articulo) {
        if (articulo == null) {
            throw new SolicitudInvalidaException(
                    "Línea %d: no existe un artículo con el código %s".formatted(numeroLinea, codigo));
        }
        return articulo;
    }

    /**
     * Exige que el artículo de la línea sea un producto terminado (criterio 7.2).
     *
     * @param numeroLinea posición de la línea empezando en 1
     * @param articulo artículo existente consultado
     */
    public void validarTipoLinea(int numeroLinea, Articulo articulo) {
        try {
            ingresoFabricacionValidator.validarTipo(articulo);
        } catch (SolicitudInvalidaException excepcion) {
            throw new SolicitudInvalidaException(formatearErrorLinea(numeroLinea, excepcion.getMessage()));
        }
    }

    /**
     * Exige el tipo de artículo seleccionado por la ruta de salida por pedido.
     *
     * @param numeroLinea posición de la línea empezando en 1
     * @param articulo artículo existente consultado
     * @param tipoEsperado tipo de artículo permitido por el endpoint
     */
    public void validarTipoLinea(int numeroLinea, Articulo articulo, TipoArticulo tipoEsperado) {
        if (tipoEsperado == TipoArticulo.PRODUCTO_TERMINADO) {
            validarTipoLinea(numeroLinea, articulo);
        } else if (articulo.getTipo() != tipoEsperado) {
            throw new SolicitudInvalidaException(
                    "Línea %d: el artículo %s no es un artículo de terceros"
                            .formatted(numeroLinea, articulo.getCodigo()));
        }
    }

    /**
     * Valida la cantidad de terceros y compara el saldo sin expandir exponentes fuera de capacidad.
     *
     * @param numeroLinea posición de la línea empezando en 1
     * @param articulo artículo de terceros bloqueado
     * @param valor cantidad recibida como texto
     * @return cantidad entera positiva que puede descontarse
     */
    public BigDecimal validarCantidadYExistenciasTerceros(int numeroLinea, Articulo articulo, String valor) {
        BigDecimal cantidad;
        try {
            cantidad = ingresoFabricacionValidator.validarCantidad(valor);
        } catch (SolicitudInvalidaException excepcion) {
            throw new SolicitudInvalidaException(formatearErrorLinea(numeroLinea, excepcion.getMessage()));
        }

        try {
            ingresoFabricacionValidator.validarRepresentabilidad(cantidad);
        } catch (SolicitudInvalidaException excepcion) {
            if (cantidad.compareTo(articulo.getExistencias()) > 0) {
                throw errorExistencias(numeroLinea, articulo, cantidad.toString());
            }
            throw new SolicitudInvalidaException(formatearErrorLinea(numeroLinea, excepcion.getMessage()));
        }

        validarExistenciasLinea(numeroLinea, articulo, cantidad);
        return cantidad;
    }

    /**
     * Valida que la cantidad de la línea sea numérica, entera, mayor o igual a 1 y representable (criterio 7.3).
     *
     * @param numeroLinea posición de la línea empezando en 1
     * @param valor cantidad recibida como texto
     * @return cantidad validada de precisión exacta
     */
    public BigDecimal validarCantidadLinea(int numeroLinea, String valor) {
        try {
            BigDecimal cantidad = ingresoFabricacionValidator.validarCantidad(valor);
            ingresoFabricacionValidator.validarRepresentabilidad(cantidad);
            return cantidad;
        } catch (SolicitudInvalidaException excepcion) {
            throw new SolicitudInvalidaException(formatearErrorLinea(numeroLinea, excepcion.getMessage()));
        }
    }

    /**
     * Comprueba que la cantidad solicitada no supere las existencias actuales del artículo (criterio 7.4).
     *
     * @param numeroLinea posición de la línea empezando en 1
     * @param articulo producto terminado con sus existencias actuales
     * @param cantidad cantidad solicitada ya validada
     */
    public void validarExistenciasLinea(int numeroLinea, Articulo articulo, BigDecimal cantidad) {
        if (cantidad.compareTo(articulo.getExistencias()) > 0) {
            throw errorExistencias(numeroLinea, articulo, formatearNumero(cantidad));
        }
    }

    /**
     * Comprueba que el código del artículo no haya aparecido en una línea anterior de la misma solicitud
     * (criterio 7.5).
     *
     * @param numeroLinea posición de la línea actual empezando en 1
     * @param codigo código del artículo evaluado
     * @param lineaPrevia número de la primera línea donde apareció el código, o null si no se ha repetido
     */
    public void validarNoDuplicadoLinea(int numeroLinea, String codigo, Integer lineaPrevia) {
        if (lineaPrevia != null) {
            throw new SolicitudInvalidaException(
                    "Línea %d: el artículo %s ya está en la línea %d".formatted(numeroLinea, codigo, lineaPrevia));
        }
    }

    private SolicitudInvalidaException errorExistencias(int numeroLinea, Articulo articulo, String cantidad) {
        return new SolicitudInvalidaException(
                "Línea %d: la cantidad solicitada (%s) supera las existencias (%s) del artículo %s"
                        .formatted(numeroLinea, cantidad, formatearNumero(articulo.getExistencias()),
                                articulo.getCodigo()));
    }

    private void exigirCampo(Object valor, String campo) {
        if (estaVacio(valor)) {
            throw new SolicitudInvalidaException("El campo %s es obligatorio".formatted(campo));
        }
    }

    private void exigirCampoLinea(int numeroLinea, Object valor, String campo) {
        if (estaVacio(valor)) {
            throw new SolicitudInvalidaException(
                    "Línea %d: el campo %s es obligatorio".formatted(numeroLinea, campo));
        }
    }

    private boolean estaVacio(Object valor) {
        return valor == null || valor instanceof String texto && texto.isBlank();
    }

    private String formatearErrorLinea(int numeroLinea, String mensaje) {
        String normalizado = Character.toLowerCase(mensaje.charAt(0)) + mensaje.substring(1);
        return "Línea %d: %s".formatted(numeroLinea, normalizado);
    }

    private String formatearNumero(BigDecimal valor) {
        if (valor.signum() == 0) {
            return "0";
        }
        return valor.stripTrailingZeros().toPlainString();
    }
}
