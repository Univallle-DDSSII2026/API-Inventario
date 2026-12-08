package co.edu.univalle.inventario.validator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.univalle.inventario.exception.SolicitudInvalidaException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ConsultaArticulosTercerosValidatorTest {

    private final ConsultaArticulosTercerosValidator validador =
            new ConsultaArticulosTercerosValidator(new ConsultaExistenciasValidator());

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void deberia_aceptar_criterio_omitido_o_en_blanco(String criterio) {
        assertThat(validador.validarCriterio(criterio)).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"AT-00001", "Motosierra", "Piñón", "ÁÉÍÓÚÜáéíóúüÑñ Az-1.5, (3/4) #2"})
    void deberia_conservar_los_caracteres_permitidos(String criterio) {
        assertThat(validador.validarCriterio(criterio)).isEqualTo(criterio);
    }

    @Test
    void deberia_recortar_solo_los_espacios_externos() {
        assertThat(validador.validarCriterio("  Piñón  de Acero  ")).isEqualTo("Piñón  de Acero");
    }

    @Test
    void deberia_medir_hasta_100_puntos_de_codigo_antes_de_recortar() {
        String cien = "á".repeat(100);
        assertThat(validador.validarCriterio(cien)).isEqualTo(cien);
        assertThat(validador.validarCriterio(" ".repeat(100))).isNull();

        for (String invalido : new String[]{cien + "a", " " + cien, " ".repeat(101), cien + "😀"}) {
            assertThatThrownBy(() -> validador.validarCriterio(invalido))
                    .isInstanceOf(SolicitudInvalidaException.class)
                    .hasMessage("El criterio de búsqueda no puede superar 100 caracteres");
        }
        assertThatThrownBy(() -> validador.validarCriterio("a".repeat(99) + "😀"))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El criterio de búsqueda contiene caracteres no permitidos");
    }

    @ParameterizedTest
    @ValueSource(strings = {"50%", "AT_00001", "Acero@", "Kit*", "😀", "a\tb", "a\nb", "\ta", "a\t", "\na", "a\n"})
    void deberia_rechazar_caracteres_fuera_del_patron_original(String criterio) {
        assertThatThrownBy(() -> validador.validarCriterio(criterio))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El criterio de búsqueda contiene caracteres no permitidos");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"abc", "0", "-1", "-999999999999999999999999"})
    void deberia_usar_la_primera_pagina_ante_un_valor_invalido(String pagina) {
        assertThat(validador.validarPagina(pagina)).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({"1, 1", "2, 2", "' 3 ', 3", "100000000, 100000000", "100000001, 100000000",
        "999999999999999999999999, 100000000"})
    void deberia_conservar_o_limitar_las_paginas_positivas(String pagina, int esperada) {
        assertThat(validador.validarPagina(pagina)).isEqualTo(esperada);
    }

    @Test
    void deberia_delegar_la_pagina_original_al_validador_de_existencias() {
        ConsultaExistenciasValidator referencia = mock(ConsultaExistenciasValidator.class);
        when(referencia.validarPagina(" 7 ")).thenReturn(7);

        assertThat(new ConsultaArticulosTercerosValidator(referencia).validarPagina(" 7 ")).isEqualTo(7);
        verify(referencia).validarPagina(" 7 ");
    }
}
