package co.edu.univalle.inventario.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import co.edu.univalle.inventario.command.ConsultarMateriasPrimasCommand;
import co.edu.univalle.inventario.dto.ConsultaMateriasPrimasDto;
import co.edu.univalle.inventario.dto.ExistenciaMateriaPrimaDto;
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

class ConsultaMateriasPrimasServiceTest {

    private static final TipoArticulo MATERIA = TipoArticulo.MATERIA_PRIMA;
    private final ExistenciasRepository repositorio = mock(ExistenciasRepository.class);
    private final ConsultaMateriasPrimasService servicio = new ConsultaMateriasPrimasService(
            repositorio, new ConsultaArticulosTercerosValidator(new ConsultaExistenciasValidator()));

    @Test
    void deberia_listar_todo_con_buscar_en_blanco_y_mostrar_siempre_2_decimales() {
        PageRequest pagina = PageRequest.of(0, 20);
        Articulo acero = Articulo.nuevo(MATERIA, "MP-00002", "Acero", "Para cadenas", "kg");
        acero.incrementarExistencias(new BigDecimal("8.5"));
        acero.definirUmbral(new BigDecimal("10"));
        Articulo tornillo = Articulo.nuevo(MATERIA, "MP-00003", "Tornillo", null, "und");
        tornillo.incrementarExistencias(new BigDecimal("12"));
        tornillo.definirUmbral(new BigDecimal("5"));
        when(repositorio.buscarPorTipo(MATERIA, null, pagina))
                .thenReturn(new PageImpl<>(List.of(acero, tornillo), pagina, 2));

        var respuesta = servicio.consultar(new ConsultarMateriasPrimasCommand("   ", "abc"));

        assertThat(respuesta).isEqualTo(new ConsultaMateriasPrimasDto(null, List.of(
                new ExistenciaMateriaPrimaDto("MP-00002", "Acero", "Para cadenas", "kg",
                        new BigDecimal("8.50"), "Stock bajo"),
                new ExistenciaMateriaPrimaDto("MP-00003", "Tornillo", null, "und",
                        new BigDecimal("12.00"), "Normal")), 1, 1));
        verify(repositorio).buscarPorTipo(MATERIA, null, pagina);
        verifyNoMoreInteractions(repositorio);
    }

    @Test
    void deberia_buscar_el_texto_recortado_en_la_pagina_interna_uno() {
        PageRequest pagina = PageRequest.of(1, 20);
        Articulo acero = Articulo.nuevo(MATERIA, "MP-00021", "Acero", null, "g");
        when(repositorio.buscarPorTipo(MATERIA, "Acero", pagina))
                .thenReturn(new PageImpl<>(List.of(acero), pagina, 21));

        var respuesta = servicio.consultar(new ConsultarMateriasPrimasCommand("  Acero  ", " 2 "));

        assertThat(respuesta).isEqualTo(new ConsultaMateriasPrimasDto(null, List.of(
                new ExistenciaMateriaPrimaDto("MP-00021", "Acero", null, "g",
                        new BigDecimal("0.00"), "Normal")), 2, 2));
        verify(repositorio).buscarPorTipo(MATERIA, "Acero", pagina);
        verifyNoMoreInteractions(repositorio);
    }

    @ParameterizedTest
    @ValueSource(strings = {"El criterio de búsqueda no puede superar 100 caracteres",
        "El criterio de búsqueda contiene caracteres no permitidos"})
    void deberia_propagar_el_rechazo_sin_consultar_el_repositorio(String mensaje) {
        ConsultaArticulosTercerosValidator validador = mock(ConsultaArticulosTercerosValidator.class);
        SolicitudInvalidaException error = new SolicitudInvalidaException(mensaje);
        when(validador.validarCriterio(" texto original ")).thenThrow(error);
        var consulta = new ConsultaMateriasPrimasService(repositorio, validador);

        assertThatThrownBy(() -> consulta.consultar(new ConsultarMateriasPrimasCommand(" texto original ", "1")))
                .isSameAs(error);
        verifyNoInteractions(repositorio);
    }

    @Test
    void deberia_informar_que_no_hay_materias_primas_registradas() {
        when(repositorio.buscarPorTipo(MATERIA, null, PageRequest.of(2, 20))).thenReturn(Page.empty());

        assertThat(servicio.consultar(new ConsultarMateriasPrimasCommand(null, "3")))
                .isEqualTo(new ConsultaMateriasPrimasDto("No hay materias primas registradas", List.of(), 1, 0));
        verify(repositorio).buscarPorTipo(MATERIA, null, PageRequest.of(2, 20));
        verifyNoMoreInteractions(repositorio);
    }

    @Test
    void deberia_informar_que_la_busqueda_no_tiene_coincidencias() {
        when(repositorio.buscarPorTipo(MATERIA, "Cobre", PageRequest.of(0, 20))).thenReturn(Page.empty());

        assertThat(servicio.consultar(new ConsultarMateriasPrimasCommand(" Cobre ", null)))
                .isEqualTo(new ConsultaMateriasPrimasDto(
                        "No se encontraron materias primas con Cobre", List.of(), 1, 0));
        verify(repositorio).buscarPorTipo(MATERIA, "Cobre", PageRequest.of(0, 20));
        verifyNoMoreInteractions(repositorio);
    }

    @Test
    void deberia_conservar_pagina_y_total_cuando_la_pagina_esta_fuera_de_rango() {
        PageRequest pagina = PageRequest.of(2, 20);
        when(repositorio.buscarPorTipo(MATERIA, null, pagina)).thenReturn(new PageImpl<>(List.of(), pagina, 21));

        assertThat(servicio.consultar(new ConsultarMateriasPrimasCommand(null, "3")))
                .isEqualTo(new ConsultaMateriasPrimasDto(null, List.of(), 3, 2));
        verify(repositorio).buscarPorTipo(MATERIA, null, pagina);
        verifyNoMoreInteractions(repositorio);
    }
}
