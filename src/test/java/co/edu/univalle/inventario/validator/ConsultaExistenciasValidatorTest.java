package co.edu.univalle.inventario.validator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import co.edu.univalle.inventario.exception.SolicitudInvalidaException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ConsultaExistenciasValidatorTest {

    private final ConsultaExistenciasValidator validador = new ConsultaExistenciasValidator();

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   "})
    void deberia_exigir_el_criterio(String criterio) {
        assertThatThrownBy(() -> validador.validarCriterio(criterio))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("Ingrese el nombre o el código del artículo");
    }

    @Test
    void deberia_rechazar_mas_de_100_caracteres_y_aceptar_exactamente_100() {
        assertThatThrownBy(() -> validador.validarCriterio("a".repeat(101)))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El criterio de búsqueda no puede superar 100 caracteres");
        assertThatCode(() -> validador.validarCriterio("a".repeat(100))).doesNotThrowAnyException();
        assertThatCode(() -> validador.validarCriterio(" " + "a".repeat(100) + " ")).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Acero@", "Cadena $", "50%", "a_b", "x;y", "<b>", "a\tb"})
    void deberia_rechazar_caracteres_no_permitidos(String criterio) {
        assertThatThrownBy(() -> validador.validarCriterio(criterio))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El criterio de búsqueda contiene caracteres no permitidos");
    }

    @Test
    void deberia_aceptar_los_caracteres_permitidos_y_recortar_los_extremos() {
        assertThat(validador.validarCriterio("Ñandú-1.5, (3/4) #2 Ácido")).isEqualTo("Ñandú-1.5, (3/4) #2 Ácido");
        assertThat(validador.validarCriterio("  Acero  templado  ")).isEqualTo("Acero  templado");
    }

    @Test
    void deberia_usar_la_pagina_recibida_o_la_primera() {
        assertThat(validador.validarPagina(null)).isEqualTo(1);
        assertThat(validador.validarPagina("1")).isEqualTo(1);
        assertThat(validador.validarPagina("3")).isEqualTo(3);
        assertThat(validador.validarPagina(" 4 ")).isEqualTo(4);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "0", "-5", "abc", "2.5"})
    void deberia_usar_la_primera_pagina_si_el_valor_no_es_un_numero_positivo(String pagina) {
        assertThat(validador.validarPagina(pagina)).isEqualTo(1);
    }

    @Test
    void deberia_limitar_la_pagina_maxima() {
        assertThat(validador.validarPagina("100000000")).isEqualTo(ConsultaExistenciasValidator.MAX_PAGINA);
        assertThat(validador.validarPagina("100000001")).isEqualTo(ConsultaExistenciasValidator.MAX_PAGINA);
        assertThat(validador.validarPagina("99999999999999999999")).isEqualTo(ConsultaExistenciasValidator.MAX_PAGINA);
    }
}