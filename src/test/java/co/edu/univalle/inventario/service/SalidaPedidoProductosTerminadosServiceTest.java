package co.edu.univalle.inventario.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import co.edu.univalle.inventario.command.RegistrarSalidaPedidoCommand;
import co.edu.univalle.inventario.command.RegistrarSalidaPedidoCommand.LineaSalidaPedido;
import co.edu.univalle.inventario.exception.SolicitudInvalidaException;
import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.EstadoExistencias;
import co.edu.univalle.inventario.model.Movimiento;
import co.edu.univalle.inventario.model.TipoArticulo;
import co.edu.univalle.inventario.notificaciones.NotificadorSalidaStockBajo;
import co.edu.univalle.inventario.repository.ArticuloRepository;
import co.edu.univalle.inventario.repository.MovimientoRepository;
import co.edu.univalle.inventario.service.SalidaPedidoProductosTerminadosService.ResultadoSalidaPedido;
import co.edu.univalle.inventario.validator.ArticuloValidator;
import co.edu.univalle.inventario.validator.IngresoFabricacionValidator;
import co.edu.univalle.inventario.validator.SalidaPedidoProductosTerminadosValidator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SalidaPedidoProductosTerminadosServiceTest {

    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Mock
    private ArticuloRepository articuloRepository;

    @Mock
    private MovimientoRepository movimientoRepository;

    @Mock
    private NotificadorSalidaStockBajo notificador;

    private SalidaPedidoProductosTerminadosService service;
    private String fechaHoy;

    @BeforeEach
    void preparar() {
        IngresoFabricacionValidator ingresoValidator = new IngresoFabricacionValidator(
            new ArticuloValidator(articuloRepository));
        SalidaPedidoProductosTerminadosValidator validator =
                new SalidaPedidoProductosTerminadosValidator(ingresoValidator);
        service = new SalidaPedidoProductosTerminadosService(articuloRepository, movimientoRepository, validator,
                notificador);
        fechaHoy = LocalDate.now(ZoneId.of("America/Bogota")).format(FORMATO_FECHA);
    }

    @Test
    void deberia_bloquear_en_orden_alfabetico_y_compartir_solicitud_id() {
        Articulo pt1 = crearArticulo(TipoArticulo.PRODUCTO_TERMINADO, "PT-00001", "Cadena", "10");
        Articulo pt2 = crearArticulo(TipoArticulo.PRODUCTO_TERMINADO, "PT-00002", "Cuchilla", "6");
        when(articuloRepository.findBloqueadoByCodigo("PT-00001")).thenReturn(Optional.of(pt1));
        when(articuloRepository.findBloqueadoByCodigo("PT-00002")).thenReturn(Optional.of(pt2));

        RegistrarSalidaPedidoCommand comando = new RegistrarSalidaPedidoCommand(
                "PED-2026-01", fechaHoy,
                List.of(new LineaSalidaPedido("PT-00002", "2"), new LineaSalidaPedido("PT-00001", "4")));

        ResultadoSalidaPedido resultado = service.registrar(comando);

        assertThat(resultado.aceptadas()).isEqualTo(2);
        assertThat(resultado.mensaje())
            .isEqualTo("Salida registrada: 2 línea(s) registrada(s) y 0 línea(s) rechazada(s)");
        assertThat(resultado.lineasRechazadas()).isEmpty();
        assertThat(pt1.getExistencias()).isEqualByComparingTo("6");
        assertThat(pt2.getExistencias()).isEqualByComparingTo("4");

        InOrder orden = inOrder(articuloRepository);
        orden.verify(articuloRepository).findBloqueadoByCodigo("PT-00001");
        orden.verify(articuloRepository).findBloqueadoByCodigo("PT-00002");

        ArgumentCaptor<Movimiento> captor = ArgumentCaptor.forClass(Movimiento.class);
        verify(movimientoRepository, times(2)).save(captor.capture());
        List<Movimiento> guardados = captor.getAllValues();
        assertThat(guardados.get(0).getSolicitudId()).isEqualTo(guardados.get(1).getSolicitudId());
        assertThat(guardados).allSatisfy(movimiento -> {
            assertThat(movimiento.getTipo()).isEqualTo("Salida");
            assertThat(movimiento.getOrigen()).isEqualTo("Pedido");
            assertThat(movimiento.getReferencia()).isEqualTo("PED-2026-01");
        });
    }

    @Test
    void deberia_registrar_parcialmente_y_reportar_rechazos_en_orden() {
        Articulo pt1 = crearArticulo(TipoArticulo.PRODUCTO_TERMINADO, "PT-00001", "Cadena", "5");
        Articulo mp1 = crearArticulo(TipoArticulo.MATERIA_PRIMA, "MP-00001", "Acero", "50");
        when(articuloRepository.findBloqueadoByCodigo("MP-00001")).thenReturn(Optional.of(mp1));
        when(articuloRepository.findBloqueadoByCodigo("PT-00001")).thenReturn(Optional.of(pt1));
        when(articuloRepository.findBloqueadoByCodigo("PT-99999")).thenReturn(Optional.empty());

        List<LineaSalidaPedido> lineas = Arrays.asList(
                new LineaSalidaPedido("PT-00001", "3"),
                null,
                new LineaSalidaPedido("PT-1", "1"),
                new LineaSalidaPedido("PT-99999", "1"),
                new LineaSalidaPedido("MP-00001", "2"),
                new LineaSalidaPedido("PT-00001", "1"));

        ResultadoSalidaPedido resultado = service.registrar(
                new RegistrarSalidaPedidoCommand("PED-PARCIAL", fechaHoy, lineas));

        assertThat(resultado.aceptadas()).isEqualTo(1);
        assertThat(resultado.mensaje())
            .isEqualTo("Salida registrada: 1 línea(s) registrada(s) y 5 línea(s) rechazada(s)");
        assertThat(resultado.lineasRechazadas()).containsExactly(
                "Línea 2: el campo Código del artículo es obligatorio",
                "Línea 3: el Código del artículo no tiene el formato XX-00000",
                "Línea 4: no existe un artículo con el código PT-99999",
                "Línea 5: el artículo MP-00001 no es un producto terminado",
                "Línea 6: el artículo PT-00001 ya está en la línea 1");
        assertThat(pt1.getExistencias()).isEqualByComparingTo("2");
        verify(movimientoRepository, times(1)).save(any(Movimiento.class));
    }

    @Test
    void deberia_no_registrar_movimientos_cuando_todas_las_lineas_son_rechazadas() {
        Articulo pt1 = crearArticulo(TipoArticulo.PRODUCTO_TERMINADO, "PT-00001", "Cadena", "2");
        when(articuloRepository.findBloqueadoByCodigo("PT-00001")).thenReturn(Optional.of(pt1));

        ResultadoSalidaPedido resultado = service.registrar(new RegistrarSalidaPedidoCommand(
                "PED-RECHAZO", fechaHoy,
                List.of(new LineaSalidaPedido("PT-00001", "5"))));

        assertThat(resultado.aceptadas()).isZero();
        assertThat(resultado.mensaje()).isEqualTo("No se registró ninguna salida. Revise las líneas rechazadas");
        assertThat(resultado.lineasRechazadas()).containsExactly(
                "Línea 1: la cantidad solicitada (5) supera las existencias (2) del artículo PT-00001");
        assertThat(pt1.getExistencias()).isEqualByComparingTo("2");
        verify(movimientoRepository, never()).save(any(Movimiento.class));
    }

    @Test
    void deberia_rechazar_toda_la_solicitud_si_falla_la_cabecera() {
        RegistrarSalidaPedidoCommand comando = new RegistrarSalidaPedidoCommand(
                "", fechaHoy, List.of(new LineaSalidaPedido("PT-00001", "1")));

        assertThatThrownBy(() -> service.registrar(comando))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El campo Referencia del pedido es obligatorio");

        verifyNoInteractions(articuloRepository, movimientoRepository);
    }

    @Test
    void deberia_permitir_en_pt_repetir_codigo_si_la_primera_cantidad_esta_vacia() {
        Articulo pt = crearArticulo(TipoArticulo.PRODUCTO_TERMINADO, "PT-00001", "Producto", "10");
        when(articuloRepository.findBloqueadoByCodigo(pt.getCodigo())).thenReturn(Optional.of(pt));
        var comando = new RegistrarSalidaPedidoCommand("PED", fechaHoy, List.of(
                new LineaSalidaPedido(pt.getCodigo(), ""), new LineaSalidaPedido(pt.getCodigo(), "2")));

        var resultado = service.registrar(comando);

        assertThat(resultado.aceptadas()).isEqualTo(1);
        assertThat(resultado.lineasRechazadas()).containsExactly("Línea 1: el campo Cantidad es obligatorio");
        assertThat(pt.getExistencias()).isEqualByComparingTo("8");
    }

    @Test
    void deberia_reservar_en_at_el_codigo_de_una_linea_con_cantidad_vacia() {
        Articulo at = crearArticulo(TipoArticulo.ARTICULO_TERCEROS, "AT-00001", "Tercero", "10");
        when(articuloRepository.findBloqueadoByCodigo(at.getCodigo())).thenReturn(Optional.of(at));
        var comando = new RegistrarSalidaPedidoCommand("PED", fechaHoy, List.of(
                new LineaSalidaPedido(" AT-00001 ", ""), new LineaSalidaPedido(at.getCodigo(), "2")));

        var resultado = service.registrarArticulosTerceros(comando);

        assertThat(resultado.aceptadas()).isZero();
        assertThat(resultado.lineasRechazadas()).containsExactly(
                "Línea 1: el campo Cantidad es obligatorio",
                "Línea 2: el artículo AT-00001 ya está en la línea 1");
        assertThat(at.getExistencias()).isEqualByComparingTo("10");
        verifyNoInteractions(movimientoRepository);
    }

    @Test
    void deberia_informar_al_notificador_el_estado_anterior_de_cada_linea_registrada() {
        Articulo pt1 = crearArticulo(TipoArticulo.PRODUCTO_TERMINADO, "PT-00001", "Cadena", "10");
        pt1.definirUmbral(new BigDecimal("5"));
        Articulo pt2 = crearArticulo(TipoArticulo.PRODUCTO_TERMINADO, "PT-00002", "Cuchilla", "3");
        pt2.definirUmbral(new BigDecimal("5"));
        when(articuloRepository.findBloqueadoByCodigo("PT-00001")).thenReturn(Optional.of(pt1));
        when(articuloRepository.findBloqueadoByCodigo("PT-00002")).thenReturn(Optional.of(pt2));

        service.registrar(new RegistrarSalidaPedidoCommand("PED-2026-02", fechaHoy,
                List.of(new LineaSalidaPedido("PT-00001", "6"), new LineaSalidaPedido("PT-00002", "1"))));

        // PT-00001 estaba Normal (10 >= 5) y quedó en 4; PT-00002 ya estaba en Stock bajo (3 < 5).
        verify(notificador).salidaRegistrada(eq(pt1), eq(EstadoExistencias.NORMAL), any(Movimiento.class));
        verify(notificador).salidaRegistrada(eq(pt2), eq(EstadoExistencias.STOCK_BAJO), any(Movimiento.class));
        assertThat(pt1.estadoExistencias()).isEqualTo(EstadoExistencias.STOCK_BAJO);
    }

    @Test
    void no_deberia_informar_al_notificador_si_la_linea_se_rechaza() {
        RegistrarSalidaPedidoCommand comando = new RegistrarSalidaPedidoCommand("PED-2026-03", fechaHoy,
                List.of(new LineaSalidaPedido("PT-99999", "1")));

        ResultadoSalidaPedido resultado = service.registrar(comando);

        assertThat(resultado.aceptadas()).isZero();
        verifyNoInteractions(notificador);
    }

    private Articulo crearArticulo(TipoArticulo tipo, String codigo, String nombre, String existencias) {
        Articulo articulo = Articulo.nuevo(tipo, codigo, nombre, null,
                tipo == TipoArticulo.MATERIA_PRIMA ? "kg" : null);
        articulo.incrementarExistencias(new BigDecimal(existencias));
        return articulo;
    }
}
