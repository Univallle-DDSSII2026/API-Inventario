package co.edu.univalle.inventario.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import co.edu.univalle.inventario.command.ConsultarMovimientosCommand;
import co.edu.univalle.inventario.dto.HistorialMovimientosDto;
import co.edu.univalle.inventario.dto.MovimientoHistorialDto;
import co.edu.univalle.inventario.exception.ArticuloNoEncontradoException;
import co.edu.univalle.inventario.exception.SolicitudInvalidaException;
import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.Movimiento;
import co.edu.univalle.inventario.model.TipoArticulo;
import co.edu.univalle.inventario.repository.ArticuloRepository;
import co.edu.univalle.inventario.repository.HistorialMovimientosRepository;
import co.edu.univalle.inventario.validator.ArticuloValidator;
import co.edu.univalle.inventario.validator.ConsultaExistenciasValidator;
import co.edu.univalle.inventario.validator.ConsultaMovimientosValidator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class ConsultaMovimientosServiceTest {

    private static final String NOMBRE = "Acero templado";

    private final ArticuloRepository articuloRepository = mock(ArticuloRepository.class);
    private final HistorialMovimientosRepository historial = mock(HistorialMovimientosRepository.class);
    private final ConsultaMovimientosService servicio = new ConsultaMovimientosService(
            articuloRepository, historial, new ConsultaMovimientosValidator(
                    new ArticuloValidator(articuloRepository), new ConsultaExistenciasValidator()));
    private final Articulo articulo = Articulo.nuevo(TipoArticulo.MATERIA_PRIMA, "MP-00001", NOMBRE, null, "kg");
    private final Movimiento compra = Movimiento.ingresoCompra(articulo, new BigDecimal("12.5"),
            LocalDate.of(2026, 12, 1), "FAC-1", "Aceros del Valle", new BigDecimal("8500.5"));
    private final Movimiento salida = Movimiento.salidaPedido(articulo, new BigDecimal("2"),
            LocalDate.of(2026, 12, 2), "PED-1", UUID.randomUUID());

    @BeforeEach
    void preparar() {
        when(articuloRepository.findByCodigo("MP-00001")).thenReturn(Optional.of(articulo));
    }

    @Test
    void deberia_consultar_sin_filtros_la_primera_pagina() {
        PageRequest pagina = PageRequest.of(0, 20);
        when(historial.consultar(null, null, null, null, pagina))
                .thenReturn(new PageImpl<>(List.of(salida, compra), pagina, 2));

        var respuesta = servicio.consultar(new ConsultarMovimientosCommand("MP-00001", null, null, null, null));

        assertThat(respuesta).isEqualTo(new HistorialMovimientosDto("MP-00001", NOMBRE, null, List.of(
                MovimientoHistorialDto.de(salida), MovimientoHistorialDto.de(compra)), 1, 1));
    }

    @Test
    void deberia_pasar_los_filtros_y_la_pagina_interna_al_repositorio() {
        PageRequest pagina = PageRequest.of(1, 20);
        when(historial.consultar(null, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), "Ingreso", pagina))
                .thenReturn(new PageImpl<>(List.of(compra), pagina, 21));

        var respuesta = servicio.consultar(new ConsultarMovimientosCommand(
                " MP-00001 ", "01/12/2026", "31/12/2026", "Ingreso", "2"));

        assertThat(respuesta).isEqualTo(new HistorialMovimientosDto("MP-00001", NOMBRE, null,
                List.of(MovimientoHistorialDto.de(compra)), 2, 2));
    }

    @Test
    void deberia_responder_con_mensaje_cuando_no_hay_movimientos() {
        PageRequest pagina = PageRequest.of(0, 20);
        when(historial.consultar(null, null, null, "Salida", pagina)).thenReturn(new PageImpl<>(List.of(), pagina, 0));

        var respuesta = servicio.consultar(new ConsultarMovimientosCommand("MP-00001", null, null, "Salida", null));

        assertThat(respuesta).isEqualTo(new HistorialMovimientosDto("MP-00001", NOMBRE,
                "No se encontraron movimientos para el artículo MP-00001 con los filtros indicados", List.of(), 1, 0));
    }

    @Test
    void deberia_lanzar_404_cuando_el_articulo_no_existe() {
        when(articuloRepository.findByCodigo("MP-99999")).thenReturn(Optional.empty());

        var command = new ConsultarMovimientosCommand("MP-99999", null, null, null, null);

        assertThatThrownBy(() -> servicio.consultar(command))
                .isInstanceOf(ArticuloNoEncontradoException.class)
                .hasMessage("No existe un artículo con el código MP-99999");
        verifyNoInteractions(historial);
    }

    @Test
    void deberia_rechazar_codigo_vacio_o_con_formato_invalido_sin_buscar() {
        assertRechazo(new ConsultarMovimientosCommand(null, null, null, null, null),
                "El campo Código del artículo es obligatorio");
        assertRechazo(new ConsultarMovimientosCommand("MP-1", null, null, null, null),
                "El Código del artículo no tiene el formato XX-00000");
        verify(articuloRepository, never()).findByCodigo(any());
    }

    @Test
    void deberia_rechazar_fechas_rango_y_tipo_invalidos_sin_consultar_el_historial() {
        assertRechazo(new ConsultarMovimientosCommand("MP-00001", "2026-12-01", null, null, null),
                "El campo Fecha desde no tiene el formato DD/MM/AAAA");
        assertRechazo(new ConsultarMovimientosCommand("MP-00001", null, "31/02/2026", null, null),
                "El campo Fecha hasta no tiene el formato DD/MM/AAAA");
        assertRechazo(new ConsultarMovimientosCommand("MP-00001", "31/12/2026", "01/12/2026", null, null),
                "La Fecha desde no puede ser posterior a la Fecha hasta");
        assertRechazo(new ConsultarMovimientosCommand("MP-00001", null, null, "Compra", null),
                "El Tipo de movimiento Compra no es válido");
    }

    private void assertRechazo(ConsultarMovimientosCommand command, String mensaje) {
        assertThatThrownBy(() -> servicio.consultar(command))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage(mensaje);
        verifyNoInteractions(historial);
    }
}
