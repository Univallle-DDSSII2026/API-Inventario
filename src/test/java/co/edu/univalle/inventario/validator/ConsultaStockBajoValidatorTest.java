package co.edu.univalle.inventario.validator;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import co.edu.univalle.inventario.exception.SolicitudInvalidaException;
import co.edu.univalle.inventario.model.TipoArticulo;

class ConsultaStockBajoValidatorTest {

    private final ConsultaStockBajoValidator validador =
            new ConsultaStockBajoValidator(new ConsultaExistenciasValidator());

    @Test
    void deberia_incluir_todos_los_tipos_cuando_no_se_envia_filtro() {
        assertThat(validador.validarTipos(null)).containsExactlyInAnyOrder(
                TipoArticulo.MATERIA_PRIMA,
                TipoArticulo.PRODUCTO_TERMINADO,
                TipoArticulo.ARTICULO_TERCEROS);
        assertThat(validador.validarTipos(List.of())).containsExactlyInAnyOrder(
                TipoArticulo.MATERIA_PRIMA,
                TipoArticulo.PRODUCTO_TERMINADO,
                TipoArticulo.ARTICULO_TERCEROS);
    }

    @Test
    void deberia_aceptar_uno_o_varios_tipos_validos_y_deduplicarlos() {
        assertThat(validador.validarTipos(List.of("Materia prima")))
                .containsExactly(TipoArticulo.MATERIA_PRIMA);
        assertThat(validador.validarTipos(List.of("Producto terminado", "Artículo de terceros", "Producto terminado")))
                .containsExactlyInAnyOrder(TipoArticulo.PRODUCTO_TERMINADO, TipoArticulo.ARTICULO_TERCEROS);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Insumo", "materia prima", "Articulo de terceros", "   ", ""})
    void deberia_rechazar_un_tipo_no_valido_con_el_mensaje_exacto(String tipoInvalido) {
        assertThatThrownBy(() -> validador.validarTipos(List.of(tipoInvalido)))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El Tipo de artículo " + tipoInvalido + " no es válido");
    }

    @Test
    void deberia_rechazar_si_alguno_de_los_tipos_recibidos_es_invalido_o_nulo() {
        assertThatThrownBy(() -> validador.validarTipos(List.of("Materia prima", "Desconocido")))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El Tipo de artículo Desconocido no es válido");
        assertThatThrownBy(() -> validador.validarTipos(Collections.singletonList(null)))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El Tipo de artículo  no es válido");
    }

    @Test
    void deberia_delegar_la_validacion_de_pagina() {
        assertThat(validador.validarPagina(null)).isEqualTo(1);
        assertThat(validador.validarPagina("3")).isEqualTo(3);
        assertThat(validador.validarPagina("abc")).isEqualTo(1);
    }
}
