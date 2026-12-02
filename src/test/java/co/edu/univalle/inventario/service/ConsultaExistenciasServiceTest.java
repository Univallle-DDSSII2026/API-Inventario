package co.edu.univalle.inventario.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import co.edu.univalle.inventario.command.ConsultarExistenciasCommand;
import co.edu.univalle.inventario.dto.ConsultaExistenciasDto;
import co.edu.univalle.inventario.exception.SolicitudInvalidaException;
import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.TipoArticulo;
import co.edu.univalle.inventario.repository.ExistenciasRepository;
import co.edu.univalle.inventario.validator.ConsultaExistenciasValidator;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

class ConsultaExistenciasServiceTest {

    private final ExistenciasRepository repositorio = mock(ExistenciasRepository.class);
    private final ConsultaExistenciasService servicio =
            new ConsultaExistenciasService(repositorio, new ConsultaExistenciasValidator());

    @Test
    void deberia_responder_con_mensaje_y_lista_vacia_si_nada_coincide() {
        when(repositorio.buscar(eq("zzz"), any(Pageable.class))).thenReturn(Page.empty());

        ConsultaExistenciasDto respuesta = servicio.consultar(new ConsultarExistenciasCommand("zzz", null));

        assertThat(respuesta.mensaje()).isEqualTo("No se encontraron artículos con el nombre o código zzz");
        assertThat(respuesta.articulos()).isEmpty();
        assertThat(respuesta.pagina()).isEqualTo(1);
        assertThat(respuesta.totalPaginas()).isZero();
    }

    @Test
    void deberia_formatear_existencias_y_umbral_segun_el_tipo() {
        Articulo materia = Articulo.nuevo(TipoArticulo.MATERIA_PRIMA, "MP-00002", "Acero", "Para cadenas", "kg");
        materia.incrementarExistencias(new BigDecimal("12.5"));
        materia.definirUmbral(new BigDecimal("10"));
        Articulo producto = Articulo.nuevo(TipoArticulo.PRODUCTO_TERMINADO, "PT-00001", "Cadena", null);
        producto.incrementarExistencias(new BigDecimal("3"));
        producto.definirUmbral(new BigDecimal("5"));
        when(repositorio.buscar(eq("a"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(materia, producto), PageRequest.of(0, 20), 2));

        ConsultaExistenciasDto respuesta = servicio.consultar(new ConsultarExistenciasCommand("a", "1"));

        assertThat(respuesta.mensaje()).isNull();
        assertThat(respuesta.pagina()).isEqualTo(1);
        assertThat(respuesta.totalPaginas()).isEqualTo(1);
        assertThat(respuesta.articulos()).hasSize(2);
        var primero = respuesta.articulos().get(0);
        assertThat(primero.codigo()).isEqualTo("MP-00002");
        assertThat(primero.tipo()).isEqualTo("Materia prima");
        assertThat(primero.descripcion()).isEqualTo("Para cadenas");
        assertThat(primero.unidadMedida()).isEqualTo("kg");
        assertThat(primero.existencias().toPlainString()).isEqualTo("12.50");
        assertThat(primero.umbralMinimo().toPlainString()).isEqualTo("10.00");
        assertThat(primero.estadoExistencias()).isEqualTo("Normal");
        var segundo = respuesta.articulos().get(1);
        assertThat(segundo.tipo()).isEqualTo("Producto terminado");
        assertThat(segundo.descripcion()).isNull();
        assertThat(segundo.unidadMedida()).isNull();
        assertThat(segundo.existencias().toPlainString()).isEqualTo("3");
        assertThat(segundo.umbralMinimo().toPlainString()).isEqualTo("5");
        assertThat(segundo.estadoExistencias()).isEqualTo("Stock bajo");
    }

    @Test
    void deberia_pedir_paginas_de_20_con_el_criterio_recortado_e_indicar_el_total() {
        Articulo articulo = Articulo.nuevo(TipoArticulo.ARTICULO_TERCEROS, "AT-00001", "Kit acero", null);
        when(repositorio.buscar(eq("acero"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(Collections.nCopies(20, articulo), PageRequest.of(1, 20), 45));

        ConsultaExistenciasDto respuesta = servicio.consultar(new ConsultarExistenciasCommand(" acero ", "2"));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(repositorio).buscar(eq("acero"), captor.capture());
        assertThat(captor.getValue().getPageNumber()).isEqualTo(1);
        assertThat(captor.getValue().getPageSize()).isEqualTo(20);
        assertThat(respuesta.articulos()).hasSize(20);
        assertThat(respuesta.pagina()).isEqualTo(2);
        assertThat(respuesta.totalPaginas()).isEqualTo(3);
    }

    @Test
    void deberia_validar_el_criterio_antes_de_consultar() {
        assertThatThrownBy(() -> servicio.consultar(new ConsultarExistenciasCommand("  ", "1")))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("Ingrese el nombre o el código del artículo");
        verifyNoInteractions(repositorio);
    }
}