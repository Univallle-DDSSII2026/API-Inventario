package co.edu.univalle.inventario.validator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import co.edu.univalle.inventario.exception.SolicitudInvalidaException;
import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.TipoArticulo;
import co.edu.univalle.inventario.repository.ArticuloRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class IngresoCompraMateriasPrimasValidatorTest {

    private IngresoCompraMateriasPrimasValidator validator;

    @BeforeEach
    void preparar() {
        ArticuloValidator articuloValidator = new ArticuloValidator(mock(ArticuloRepository.class));
        IngresoFabricacionValidator fabricacionValidator = new IngresoFabricacionValidator(articuloValidator);
        IngresoCompraTercerosValidator compraValidator = new IngresoCompraTercerosValidator(fabricacionValidator);
        validator = new IngresoCompraMateriasPrimasValidator(compraValidator);
    }

    @Test
    void deberia_aceptar_materia_prima_y_rechazar_otros_tipos() {
        Articulo producto = Articulo.nuevo(TipoArticulo.PRODUCTO_TERMINADO, "PT-00001", "Cadena", null);
        Articulo tercero = Articulo.nuevo(TipoArticulo.ARTICULO_TERCEROS, "AT-00001", "Motosierra", null);

        assertThatCode(() -> validator.validarTipo(materia("kg"))).doesNotThrowAnyException();
        assertThatThrownBy(() -> validator.validarTipo(producto))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El artículo PT-00001 no es una materia prima");
        assertThatThrownBy(() -> validator.validarTipo(tercero))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El artículo AT-00001 no es una materia prima");
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "10", "1000", " 25 ", "3.0"})
    void deberia_aceptar_cantidades_enteras_cuando_la_unidad_es_und(String cantidad) {
        assertThat(validator.validarCantidad(materia("und"), cantidad)).isPositive();
    }

    @ParameterizedTest
    @CsvSource({
        "abc, La Cantidad debe ser un valor numérico",
        "2.5, La Cantidad debe ser un número entero",
        "0.5, La Cantidad debe ser un número entero",
        "0, La Cantidad debe ser mayor o igual a 1",
        "-3, La Cantidad debe ser mayor o igual a 1"
    })
    void deberia_rechazar_cantidades_invalidas_cuando_la_unidad_es_und(String cantidad, String mensajeEsperado) {
        assertThatThrownBy(() -> validator.validarCantidad(materia("und"), cantidad))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage(mensajeEsperado);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.01", "0.5", "2.5", "2.50", "2.500", "100", "1000000", " 7.25 "})
    void deberia_aceptar_cantidades_con_hasta_2_decimales_cuando_la_unidad_no_es_und(String cantidad) {
        assertThat(validator.validarCantidad(materia("kg"), cantidad)).isPositive();
    }

    @Test
    void deberia_quitar_los_ceros_sobrantes_de_la_cantidad_decimal() {
        assertThat(validator.validarCantidad(materia("kg"), "2.50")).isEqualByComparingTo("2.5");
        assertThat(validator.validarCantidad(materia("kg"), "2.50").scale()).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({
        "abc, La Cantidad debe ser un valor numérico",
        "1.234, La Cantidad admite máximo 2 decimales",
        "0.001, La Cantidad admite máximo 2 decimales",
        "0, 'La Cantidad debe ser mayor o igual a 0,01'",
        "0.00, 'La Cantidad debe ser mayor o igual a 0,01'",
        "-5, 'La Cantidad debe ser mayor o igual a 0,01'"
    })
    void deberia_rechazar_cantidades_invalidas_cuando_la_unidad_no_es_und(String cantidad, String mensajeEsperado) {
        assertThatThrownBy(() -> validator.validarCantidad(materia("kg"), cantidad))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage(mensajeEsperado);
    }

    private static Articulo materia(String unidadMedida) {
        return Articulo.nuevo(TipoArticulo.MATERIA_PRIMA, "MP-00001", "Insumo", null, unidadMedida);
    }
}
