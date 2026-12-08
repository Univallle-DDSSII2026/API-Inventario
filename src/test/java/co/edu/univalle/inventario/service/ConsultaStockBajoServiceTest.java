package co.edu.univalle.inventario.service;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import co.edu.univalle.inventario.command.ConsultarStockBajoCommand;
import co.edu.univalle.inventario.dto.ConsultaStockBajoDto;
import co.edu.univalle.inventario.exception.SolicitudInvalidaException;
import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.TipoArticulo;
import co.edu.univalle.inventario.repository.ExistenciasRepository;
import co.edu.univalle.inventario.validator.ConsultaExistenciasValidator;
import co.edu.univalle.inventario.validator.ConsultaStockBajoValidator;

class ConsultaStockBajoServiceTest {

    private final ExistenciasRepository repositorio = mock(ExistenciasRepository.class);
    private final ConsultaStockBajoService servicio = new ConsultaStockBajoService(
            repositorio, new ConsultaStockBajoValidator(new ConsultaExistenciasValidator()));

    @Test
    void deberia_responder_con_mensaje_y_lista_vacia_cuando_no_hay_stock_bajo() {
        when(repositorio.buscarEnStockBajo(any(), any(Pageable.class))).thenReturn(Page.empty());

        ConsultaStockBajoDto respuesta = servicio.consultar(new ConsultarStockBajoCommand(null, null));

        assertThat(respuesta.mensaje()).isEqualTo("No hay artículos con existencias por debajo de su umbral mínimo");
        assertThat(respuesta.articulos()).isEmpty();
        assertThat(respuesta.pagina()).isEqualTo(1);
        assertThat(respuesta.totalPaginas()).isZero();
    }

    @Test
    void deberia_calcular_faltante_y_formatear_cada_fila_segun_el_tipo() {
        Articulo materiaDecimal = Articulo.nuevo(
                TipoArticulo.MATERIA_PRIMA, "MP-00001", "Acero templado", null, "kg");
        materiaDecimal.incrementarExistencias(new BigDecimal("2.50"));
        materiaDecimal.definirUmbral(new BigDecimal("10.00"));

        Articulo materiaEntera = Articulo.nuevo(
                TipoArticulo.MATERIA_PRIMA, "MP-00002", "Tornillo", null, "und");
        materiaEntera.incrementarExistencias(new BigDecimal("1"));
        materiaEntera.definirUmbral(new BigDecimal("5"));

        Articulo producto = Articulo.nuevo(
                TipoArticulo.PRODUCTO_TERMINADO, "PT-00001", "Cadena Ripit", null);
        producto.incrementarExistencias(new BigDecimal("2"));
        producto.definirUmbral(new BigDecimal("6"));

        Articulo terceros = Articulo.nuevo(
                TipoArticulo.ARTICULO_TERCEROS, "AT-00001", "Kit motosierra", null);
        terceros.definirUmbral(new BigDecimal("3"));

        when(repositorio.buscarEnStockBajo(any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(
                        List.of(materiaDecimal, materiaEntera, producto, terceros), PageRequest.of(0, 20), 4));

        ConsultaStockBajoDto respuesta = servicio.consultar(new ConsultarStockBajoCommand(null, "1"));

        assertThat(respuesta.mensaje()).isNull();
        assertThat(respuesta.pagina()).isEqualTo(1);
        assertThat(respuesta.totalPaginas()).isEqualTo(1);
        assertThat(respuesta.articulos()).hasSize(4);

        var filaMpDecimal = respuesta.articulos().get(0);
        assertThat(filaMpDecimal.codigo()).isEqualTo("MP-00001");
        assertThat(filaMpDecimal.tipo()).isEqualTo("Materia prima");
        assertThat(filaMpDecimal.unidadMedida()).isEqualTo("kg");
        assertThat(filaMpDecimal.existencias().toPlainString()).isEqualTo("2.50");
        assertThat(filaMpDecimal.umbralMinimo().toPlainString()).isEqualTo("10.00");
        assertThat(filaMpDecimal.faltante().toPlainString()).isEqualTo("7.50");

        var filaMpEntera = respuesta.articulos().get(1);
        assertThat(filaMpEntera.unidadMedida()).isEqualTo("und");
        assertThat(filaMpEntera.existencias().toPlainString()).isEqualTo("1.00");
        assertThat(filaMpEntera.umbralMinimo().toPlainString()).isEqualTo("5");
        assertThat(filaMpEntera.faltante().toPlainString()).isEqualTo("4.00");

        var filaPt = respuesta.articulos().get(2);
        assertThat(filaPt.tipo()).isEqualTo("Producto terminado");
        assertThat(filaPt.unidadMedida()).isNull();
        assertThat(filaPt.existencias().toPlainString()).isEqualTo("2");
        assertThat(filaPt.umbralMinimo().toPlainString()).isEqualTo("6");
        assertThat(filaPt.faltante().toPlainString()).isEqualTo("4");

        var filaAt = respuesta.articulos().get(3);
        assertThat(filaAt.tipo()).isEqualTo("Artículo de terceros");
        assertThat(filaAt.unidadMedida()).isNull();
        assertThat(filaAt.existencias().toPlainString()).isEqualTo("0");
        assertThat(filaAt.umbralMinimo().toPlainString()).isEqualTo("3");
        assertThat(filaAt.faltante().toPlainString()).isEqualTo("3");
    }

    @Test
    @SuppressWarnings("unchecked")
    void deberia_paginar_de_20_en_20_y_enviar_los_tipos_filtrados_al_repositorio() {
        Articulo articulo = Articulo.nuevo(TipoArticulo.PRODUCTO_TERMINADO, "PT-00001", "Cadena", null);
        articulo.definirUmbral(new BigDecimal("5"));
        when(repositorio.buscarEnStockBajo(any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(Collections.nCopies(20, articulo), PageRequest.of(1, 20), 45));

        ConsultaStockBajoDto respuesta = servicio.consultar(
                new ConsultarStockBajoCommand(List.of("Producto terminado"), "2"));

        ArgumentCaptor<Collection<TipoArticulo>> tiposCaptor = ArgumentCaptor.forClass(Collection.class);
        ArgumentCaptor<Pageable> pageCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(repositorio).buscarEnStockBajo(tiposCaptor.capture(), pageCaptor.capture());

        assertThat(tiposCaptor.getValue()).containsExactly(TipoArticulo.PRODUCTO_TERMINADO);
        assertThat(pageCaptor.getValue().getPageNumber()).isEqualTo(1);
        assertThat(pageCaptor.getValue().getPageSize()).isEqualTo(20);
        assertThat(respuesta.articulos()).hasSize(20);
        assertThat(respuesta.pagina()).isEqualTo(2);
        assertThat(respuesta.totalPaginas()).isEqualTo(3);
    }

    @Test
    void deberia_validar_los_tipos_antes_de_consultar_el_repositorio() {
        assertThatThrownBy(() -> servicio.consultar(new ConsultarStockBajoCommand(List.of("Otro"), "1")))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El Tipo de artículo Otro no es válido");
        verifyNoInteractions(repositorio);
    }
}
