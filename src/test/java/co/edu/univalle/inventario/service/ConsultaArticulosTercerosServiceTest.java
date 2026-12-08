package co.edu.univalle.inventario.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import co.edu.univalle.inventario.command.ConsultarArticulosTercerosCommand;
import co.edu.univalle.inventario.dto.ConsultaArticulosTercerosDto;
import co.edu.univalle.inventario.dto.ExistenciaArticuloTercerosDto;
import co.edu.univalle.inventario.exception.SolicitudInvalidaException;
import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.TipoArticulo;
import co.edu.univalle.inventario.repository.ExistenciasRepository;
import co.edu.univalle.inventario.validator.ConsultaArticulosTercerosValidator;
import co.edu.univalle.inventario.validator.ConsultaExistenciasValidator;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class ConsultaArticulosTercerosServiceTest {

    private static final TipoArticulo TERCEROS = TipoArticulo.ARTICULO_TERCEROS;
    private final ExistenciasRepository repositorio = mock(ExistenciasRepository.class);
    private final ConsultaArticulosTercerosService servicio = new ConsultaArticulosTercerosService(
            repositorio, new ConsultaArticulosTercerosValidator(new ConsultaExistenciasValidator()));

    @Test
    void deberia_listar_terceros_con_criterio_nulo_y_pagina_interna_cero() {
        PageRequest pagina = PageRequest.of(0, 20);
        Articulo articulo = Articulo.nuevo(TERCEROS, "AT-00001", "Piñón", "Repuesto");
        articulo.incrementarExistencias(new BigDecimal("18.00"));
        articulo.definirUmbral(new BigDecimal("20"));
        when(repositorio.buscarPorTipo(TERCEROS, null, pagina))
                .thenReturn(new PageImpl<>(List.of(articulo), pagina, 1));

        var respuesta = servicio.consultar(new ConsultarArticulosTercerosCommand("   ", "abc"));

        assertThat(respuesta).isEqualTo(new ConsultaArticulosTercerosDto(null, List.of(
                new ExistenciaArticuloTercerosDto("AT-00001", "Piñón", "Repuesto", new BigDecimal("18"),
                        "Stock bajo")), 1, 1));
        verify(repositorio).buscarPorTipo(TERCEROS, null, pagina);
        verifyNoMoreInteractions(repositorio);
    }

    @Test
    void deberia_buscar_el_criterio_recortado_en_la_pagina_interna_uno() {
        PageRequest pagina = PageRequest.of(1, 20);
        Articulo articulo = Articulo.nuevo(TERCEROS, "AT-00021", "Piñón", null);
        when(repositorio.buscarPorTipo(TERCEROS, "Piñón", pagina))
                .thenReturn(new PageImpl<>(List.of(articulo), pagina, 21));

        var respuesta = servicio.consultar(new ConsultarArticulosTercerosCommand("  Piñón  ", " 2 "));

        assertThat(respuesta).isEqualTo(new ConsultaArticulosTercerosDto(null, List.of(
                new ExistenciaArticuloTercerosDto("AT-00021", "Piñón", null, BigDecimal.ZERO, "Normal")), 2, 2));
        verify(repositorio).buscarPorTipo(TERCEROS, "Piñón", pagina);
        verifyNoMoreInteractions(repositorio);
    }

    @ParameterizedTest
    @ValueSource(strings = {"El criterio de búsqueda no puede superar 100 caracteres",
        "El criterio de búsqueda contiene caracteres no permitidos"})
    void deberia_propagar_el_rechazo_sin_consultar_el_repositorio(String mensaje) {
        ConsultaArticulosTercerosValidator validador = mock(ConsultaArticulosTercerosValidator.class);
        SolicitudInvalidaException error = new SolicitudInvalidaException(mensaje);
        when(validador.validarCriterio(" criterio original ")).thenThrow(error);
        var consulta = new ConsultaArticulosTercerosService(repositorio, validador);

        assertThatThrownBy(() -> consulta.consultar(new ConsultarArticulosTercerosCommand(" criterio original ", "1")))
                .isSameAs(error);
        verifyNoInteractions(repositorio);
    }

    @Test
    void deberia_informar_que_no_hay_terceros_en_el_listado_general() {
        when(repositorio.buscarPorTipo(TERCEROS, null, PageRequest.of(2, 20))).thenReturn(Page.empty());

        assertThat(servicio.consultar(new ConsultarArticulosTercerosCommand(null, "3")))
                .isEqualTo(new ConsultaArticulosTercerosDto(
                        "No hay artículos de terceros registrados", List.of(), 1, 0));
        verify(repositorio).buscarPorTipo(TERCEROS, null, PageRequest.of(2, 20));
        verifyNoMoreInteractions(repositorio);
    }

    @Test
    void deberia_informar_que_la_busqueda_no_tiene_coincidencias() {
        when(repositorio.buscarPorTipo(TERCEROS, "Piñón", PageRequest.of(2, 20))).thenReturn(Page.empty());

        assertThat(servicio.consultar(new ConsultarArticulosTercerosCommand(" Piñón ", "3")))
                .isEqualTo(new ConsultaArticulosTercerosDto(
                        "No se encontraron artículos de terceros con Piñón", List.of(), 1, 0));
        verify(repositorio).buscarPorTipo(TERCEROS, "Piñón", PageRequest.of(2, 20));
        verifyNoMoreInteractions(repositorio);
    }

    @Test
    void deberia_conservar_pagina_y_total_cuando_la_pagina_esta_fuera_de_rango() {
        PageRequest pagina = PageRequest.of(2, 20);
        when(repositorio.buscarPorTipo(TERCEROS, null, pagina)).thenReturn(new PageImpl<>(List.of(), pagina, 21));

        assertThat(servicio.consultar(new ConsultarArticulosTercerosCommand(null, "3")))
                .isEqualTo(new ConsultaArticulosTercerosDto(null, List.of(), 3, 2));
        verify(repositorio).buscarPorTipo(TERCEROS, null, pagina);
        verifyNoMoreInteractions(repositorio);
    }
}
