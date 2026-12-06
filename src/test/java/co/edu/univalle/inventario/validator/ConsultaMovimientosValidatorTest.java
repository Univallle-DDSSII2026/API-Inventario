package co.edu.univalle.inventario.validator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import co.edu.univalle.inventario.exception.SolicitudInvalidaException;
import co.edu.univalle.inventario.repository.ArticuloRepository;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ConsultaMovimientosValidatorTest {

    private final ConsultaMovimientosValidator validator = new ConsultaMovimientosValidator(
            new ArticuloValidator(mock(ArticuloRepository.class)), new ConsultaExistenciasValidator());

    @Test
    void deberia_normalizar_el_codigo_sin_espacios_externos() {
        assertThat(validator.validarCodigo("  PT-00001 ")).isEqualTo("PT-00001");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void deberia_exigir_el_codigo(String codigo) {
        assertThatThrownBy(() -> validator.validarCodigo(codigo))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El campo Código del artículo es obligatorio");
    }

    @ParameterizedTest
    @ValueSource(strings = {"PT-1", "pt-00001", "XX-00001", "PT-000012", "PT00001"})
    void deberia_rechazar_codigo_con_formato_invalido(String codigo) {
        assertThatThrownBy(() -> validator.validarCodigo(codigo))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El Código del artículo no tiene el formato XX-00000");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void deberia_tratar_una_fecha_vacia_como_sin_filtro(String fecha) {
        assertThat(validator.validarFecha(fecha, "Fecha desde")).isNull();
    }

    @Test
    void deberia_aceptar_una_fecha_con_formato_valido() {
        assertThat(validator.validarFecha("02/12/2026", "Fecha desde")).isEqualTo(LocalDate.of(2026, 12, 2));
        assertThat(validator.validarFecha(" 29/02/2028 ", "Fecha hasta")).isEqualTo(LocalDate.of(2028, 2, 29));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-12-02", "2/12/2026", "31/02/2026", "29/02/2027", "32/01/2026", "00/01/2026",
        "01/13/2026", "01/01/0000", "ab/cd/efgh"})
    void deberia_rechazar_fechas_con_formato_invalido_indicando_el_campo(String fecha) {
        assertThatThrownBy(() -> validator.validarFecha(fecha, "Fecha desde"))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El campo Fecha desde no tiene el formato DD/MM/AAAA");
        assertThatThrownBy(() -> validator.validarFecha(fecha, "Fecha hasta"))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El campo Fecha hasta no tiene el formato DD/MM/AAAA");
    }

    @Test
    void deberia_rechazar_una_fecha_desde_posterior_a_la_fecha_hasta() {
        LocalDate desde = LocalDate.of(2026, 12, 2);
        LocalDate hasta = LocalDate.of(2026, 12, 1);

        assertThatThrownBy(() -> validator.validarRango(desde, hasta))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("La Fecha desde no puede ser posterior a la Fecha hasta");
    }

    @Test
    void deberia_aceptar_rangos_iguales_incompletos_o_vacios() {
        LocalDate dia = LocalDate.of(2026, 12, 1);

        assertThatCode(() -> validator.validarRango(dia, dia)).doesNotThrowAnyException();
        assertThatCode(() -> validator.validarRango(dia, null)).doesNotThrowAnyException();
        assertThatCode(() -> validator.validarRango(null, dia)).doesNotThrowAnyException();
        assertThatCode(() -> validator.validarRango(null, null)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void deberia_incluir_ambos_tipos_cuando_no_se_envia_el_tipo(String tipo) {
        assertThat(validator.validarTipoMovimiento(tipo)).isNull();
    }

    @Test
    void deberia_aceptar_ingreso_y_salida() {
        assertThat(validator.validarTipoMovimiento("Ingreso")).isEqualTo("Ingreso");
        assertThat(validator.validarTipoMovimiento(" Salida ")).isEqualTo("Salida");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Compra", "ingreso", "SALIDA", "Entrada"})
    void deberia_rechazar_un_tipo_de_movimiento_distinto_de_ingreso_o_salida(String tipo) {
        assertThatThrownBy(() -> validator.validarTipoMovimiento(tipo))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El Tipo de movimiento %s no es válido".formatted(tipo));
    }

    @Test
    void deberia_aplicar_la_convencion_de_paginas_de_la_consulta_de_existencias() {
        assertThat(validator.validarPagina(null)).isEqualTo(1);
        assertThat(validator.validarPagina("3")).isEqualTo(3);
        assertThat(validator.validarPagina("abc")).isEqualTo(1);
        assertThat(validator.validarPagina("-2")).isEqualTo(1);
    }
}
