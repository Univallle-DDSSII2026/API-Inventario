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
 * Valida la cabecera y cada línea de una salida de insumos por fabricación (HU_CUTIT_12). Reutiliza las reglas de
 * fecha y referencia de HU_CUTIT_03, las de línea de HU_CUTIT_04 y las de cantidad de materias primas de HU_CUTIT_15.
 */
@Component
@RequiredArgsConstructor
public class SalidaFabricacionValidator {

    private final IngresoFabricacionValidator ingresoValidator;
    private final IngresoCompraMateriasPrimasValidator materiaPrimaValidator;
    private final SalidaPedidoProductosTerminadosValidator lineasValidator;

    /**
     * Comprueba que la Referencia de fabricación y la Fecha estén presentes y no vacías (criterio 3).
     *
     * @param referenciaFabricacion referencia de fabricación recibida
     * @param fecha fecha recibida
     */
    public void validarObligatoriosCabecera(Object referenciaFabricacion, Object fecha) {
        exigirCampo(referenciaFabricacion, "Referencia de fabricación");
        exigirCampo(fecha, "Fecha");
    }

    /**
     * Valida que la fecha tenga formato DD/MM/AAAA y esté dentro de los últimos 30 días (criterio 4).
     *
     * @param valor fecha recibida
     * @param hoy fecha actual en la zona horaria del inventario
     * @return fecha validada
     */
    public LocalDate validarFecha(Object valor, LocalDate hoy) {
        return ingresoValidator.validarFecha(valor, hoy);
    }

    /**
     * Valida que la Referencia de fabricación no supere 30 caracteres (criterio 5).
     *
     * @param valor referencia recibida
     * @return referencia validada sin alteraciones
     */
    public String validarReferencia(Object valor) {
        return ingresoValidator.validarReferencia(valor);
    }

    /**
     * Valida que la solicitud tenga entre 1 y 50 líneas (criterio 6).
     *
     * @param lineas lista de líneas recibida
     */
    public void validarCantidadLineas(List<?> lineas) {
        lineasValidator.validarCantidadLineas(lineas);
    }

    /**
     * Comprueba que el Código del artículo y la Cantidad de la línea no estén vacíos (criterio 7).
     *
     * @param numeroLinea posición de la línea empezando en 1
     * @param codigo código recibido
     * @param cantidad cantidad recibida como texto
     */
    public void validarObligatoriosLinea(int numeroLinea, Object codigo, String cantidad) {
        lineasValidator.validarObligatoriosLinea(numeroLinea, codigo, cantidad);
    }

    /**
     * Valida el formato XX-00000 del código de la línea (criterio 8).
     *
     * @param numeroLinea posición de la línea empezando en 1
     * @param valor código recibido
     * @return código sin espacios en los extremos
     */
    public String validarCodigoLinea(int numeroLinea, Object valor) {
        return lineasValidator.validarCodigoLinea(numeroLinea, valor);
    }

    /**
     * Exige que el artículo de la línea exista (criterio 8).
     *
     * @param numeroLinea posición de la línea empezando en 1
     * @param codigo código consultado
     * @param articulo artículo encontrado, o null si no existe
     * @return el artículo existente
     */
    public Articulo exigirArticuloExistente(int numeroLinea, String codigo, Articulo articulo) {
        return lineasValidator.exigirArticuloExistente(numeroLinea, codigo, articulo);
    }

    /**
     * Exige que el artículo sea una materia prima o un artículo de terceros (criterio 8).
     *
     * @param numeroLinea posición de la línea empezando en 1
     * @param articulo artículo existente consultado
     */
    public void validarTipoLinea(int numeroLinea, Articulo articulo) {
        if (articulo.getTipo() != TipoArticulo.MATERIA_PRIMA && articulo.getTipo() != TipoArticulo.ARTICULO_TERCEROS) {
            throw new SolicitudInvalidaException(
                    "Línea %d: el artículo %s no es una materia prima ni un artículo de terceros"
                            .formatted(numeroLinea, articulo.getCodigo()));
        }
    }

    /**
     * Comprueba que el código no haya aparecido en una línea anterior de la misma solicitud (criterio 9).
     *
     * @param numeroLinea posición de la línea actual empezando en 1
     * @param codigo código evaluado
     * @param lineaPrevia número de la primera línea donde apareció el código, o null si no se ha repetido
     */
    public void validarNoDuplicadoLinea(int numeroLinea, String codigo, Integer lineaPrevia) {
        lineasValidator.validarNoDuplicadoLinea(numeroLinea, codigo, lineaPrevia);
    }

    /**
     * Valida la Cantidad según el artículo (criterios 10 a 12): numérica; entera y mayor o igual a 1 si es un
     * artículo de terceros o una materia prima en "und"; con máximo 2 decimales y mayor o igual a 0,01 en las demás
     * materias primas.
     *
     * @param numeroLinea posición de la línea empezando en 1
     * @param articulo materia prima o artículo de terceros de la línea
     * @param valor cantidad recibida como texto
     * @return cantidad validada de precisión exacta
     */
    public BigDecimal validarCantidadLinea(int numeroLinea, Articulo articulo, String valor) {
        try {
            BigDecimal cantidad = articulo.getTipo() == TipoArticulo.MATERIA_PRIMA
                    ? materiaPrimaValidator.validarCantidad(articulo, valor)
                    : ingresoValidator.validarCantidad(valor);
            ingresoValidator.validarRepresentabilidad(cantidad);
            return cantidad;
        } catch (SolicitudInvalidaException excepcion) {
            String mensaje = excepcion.getMessage();
            throw new SolicitudInvalidaException("Línea %d: %s"
                    .formatted(numeroLinea, Character.toLowerCase(mensaje.charAt(0)) + mensaje.substring(1)));
        }
    }

    /**
     * Comprueba que la cantidad solicitada no supere las existencias actuales del artículo (criterio 13).
     *
     * @param numeroLinea posición de la línea empezando en 1
     * @param articulo artículo con sus existencias actuales
     * @param cantidad cantidad solicitada ya validada
     */
    public void validarExistenciasLinea(int numeroLinea, Articulo articulo, BigDecimal cantidad) {
        lineasValidator.validarExistenciasLinea(numeroLinea, articulo, cantidad);
    }

    private void exigirCampo(Object valor, String campo) {
        if (valor == null || valor instanceof String texto && texto.isBlank()) {
            throw new SolicitudInvalidaException("El campo %s es obligatorio".formatted(campo));
        }
    }
}