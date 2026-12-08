package co.edu.univalle.inventario.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import co.edu.univalle.inventario.command.RegistrarIngresoCompraMateriasPrimasCommand;
import co.edu.univalle.inventario.exception.ArticuloNoEncontradoException;
import co.edu.univalle.inventario.exception.SolicitudInvalidaException;
import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.EstadoExistencias;
import co.edu.univalle.inventario.model.Movimiento;
import co.edu.univalle.inventario.model.TipoArticulo;
import co.edu.univalle.inventario.notificaciones.NotificadorStock;
import co.edu.univalle.inventario.repository.ArticuloRepository;
import co.edu.univalle.inventario.repository.MovimientoRepository;
import co.edu.univalle.inventario.validator.ArticuloValidator;
import co.edu.univalle.inventario.validator.IngresoCompraMateriasPrimasValidator;
import co.edu.univalle.inventario.validator.IngresoCompraTercerosValidator;
import co.edu.univalle.inventario.validator.IngresoFabricacionValidator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class IngresoCompraMateriasPrimasServiceTest {

    private static final DateTimeFormatter FORMATO = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private ArticuloRepository articuloRepository;
    private MovimientoRepository movimientoRepository;
    private NotificadorStock notificador;
    private IngresoCompraMateriasPrimasService servicio;
    private String fechaHoy;

    @BeforeEach
    void preparar() {
        articuloRepository = mock(ArticuloRepository.class);
        movimientoRepository = mock(MovimientoRepository.class);
        ArticuloValidator articuloValidator = new ArticuloValidator(articuloRepository);
        IngresoFabricacionValidator fabricacionValidator = new IngresoFabricacionValidator(articuloValidator);
        IngresoCompraTercerosValidator compraValidator = new IngresoCompraTercerosValidator(fabricacionValidator);
        IngresoCompraMateriasPrimasValidator validator = new IngresoCompraMateriasPrimasValidator(compraValidator);
        notificador = mock(NotificadorStock.class);
        servicio = new IngresoCompraMateriasPrimasService(
                articuloRepository, movimientoRepository, validator, compraValidator, notificador);
        fechaHoy = LocalDate.now(ZoneId.of("America/Bogota")).format(FORMATO);
    }

    @Test
    void deberia_registrar_movimiento_de_compra_con_cantidad_decimal_e_incrementar_existencias() {
        Articulo articulo = Articulo.nuevo(
                TipoArticulo.MATERIA_PRIMA, "MP-00002", "Acero inoxidable", null, "kg");
        articulo.incrementarExistencias(new BigDecimal("4.00"));
        when(articuloRepository.findBloqueadoByCodigo("MP-00002")).thenReturn(Optional.of(articulo));

        var command = new RegistrarIngresoCompraMateriasPrimasCommand(
                "MP-00002", "2.50", fechaHoy, "FAC-2026-010", "Aceros del Valle", "8500.50");

        String mensaje = servicio.registrar(command);

        assertThat(mensaje)
            .isEqualTo("Ingreso registrado: 2.5 de MP-00002 – Acero inoxidable. Existencias actuales: 6.5");
        assertThat(articulo.getExistencias()).isEqualByComparingTo("6.5");

        ArgumentCaptor<Movimiento> captor = ArgumentCaptor.forClass(Movimiento.class);
        verify(movimientoRepository).save(captor.capture());
        Movimiento guardado = captor.getValue();
        assertThat(guardado.getArticulo()).isSameAs(articulo);
        assertThat(guardado.getTipo()).isEqualTo("Ingreso");
        assertThat(guardado.getOrigen()).isEqualTo("Compra");
        assertThat(guardado.getCantidad()).isEqualByComparingTo("2.5");
        assertThat(guardado.getReferencia()).isEqualTo("FAC-2026-010");
        assertThat(guardado.getProveedor()).isEqualTo("Aceros del Valle");
        assertThat(guardado.getCostoUnitario()).isEqualByComparingTo("8500.50");
        assertThat(guardado.getSolicitudId()).isNotNull();
        assertThat(guardado.getFechaRegistro()).isNotNull();
    }

    @Test
    void deberia_registrar_cantidad_entera_cuando_la_unidad_es_und() {
        Articulo articulo = Articulo.nuevo(TipoArticulo.MATERIA_PRIMA, "MP-00003", "Tornillos", null, "und");
        articulo.incrementarExistencias(new BigDecimal("94"));
        when(articuloRepository.findBloqueadoByCodigo("MP-00003")).thenReturn(Optional.of(articulo));

        var command = new RegistrarIngresoCompraMateriasPrimasCommand(
                "MP-00003", "6", fechaHoy, "OC-2026-05", "Ferretería Central", "300");

        String mensaje = servicio.registrar(command);

        assertThat(mensaje)
                .isEqualTo("Ingreso registrado: 6 de MP-00003 – Tornillos. Existencias actuales: 100");
        assertThat(articulo.getExistencias()).isEqualByComparingTo("100");
    }

    @Test
    void deberia_avisar_la_reposicion_con_el_estado_que_tenia_antes_del_ingreso() {
        Articulo articulo = Articulo.nuevo(TipoArticulo.MATERIA_PRIMA, "MP-00004", "Acero rolado", null, "kg");
        articulo.definirUmbral(new BigDecimal("12.5"));
        articulo.incrementarExistencias(new BigDecimal("0.25"));
        when(articuloRepository.findBloqueadoByCodigo("MP-00004")).thenReturn(Optional.of(articulo));

        servicio.registrar(new RegistrarIngresoCompraMateriasPrimasCommand(
                "MP-00004", "20", fechaHoy, "FAC-1", "Proveedor", "10000"));

        verify(notificador).notificarReposicion(articulo, EstadoExistencias.STOCK_BAJO);
        assertThat(articulo.estadoExistencias()).isEqualTo(EstadoExistencias.NORMAL);
    }

    @Test
    void no_deberia_avisar_nada_si_el_ingreso_se_rechaza() {
        when(articuloRepository.findBloqueadoByCodigo("MP-99999")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.registrar(new RegistrarIngresoCompraMateriasPrimasCommand(
                "MP-99999", "2", fechaHoy, "FAC-1", "Proveedor", "10000")))
                .isInstanceOf(ArticuloNoEncontradoException.class);

        verifyNoInteractions(notificador);
    }

    @Test
    void deberia_lanzar_404_cuando_el_articulo_no_existe() {
        when(articuloRepository.findBloqueadoByCodigo("MP-99999")).thenReturn(Optional.empty());

        var command = new RegistrarIngresoCompraMateriasPrimasCommand(
                "MP-99999", "2", fechaHoy, "FAC-1", "Proveedor", "10000");

        assertThatThrownBy(() -> servicio.registrar(command))
                .isInstanceOf(ArticuloNoEncontradoException.class)
                .hasMessage("No existe un artículo con el código MP-99999");
        verify(movimientoRepository, never()).save(any());
    }

    @Test
    void deberia_rechazar_si_el_articulo_no_es_una_materia_prima() {
        Articulo tercero = Articulo.nuevo(TipoArticulo.ARTICULO_TERCEROS, "AT-00001", "Motosierra", null);
        when(articuloRepository.findBloqueadoByCodigo("AT-00001")).thenReturn(Optional.of(tercero));

        var command = new RegistrarIngresoCompraMateriasPrimasCommand(
                "AT-00001", "2", fechaHoy, "FAC-1", "Proveedor", "10000");

        assertThatThrownBy(() -> servicio.registrar(command))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El artículo AT-00001 no es una materia prima");
        verify(movimientoRepository, never()).save(any());
    }

    @Test
    void deberia_rechazar_cantidad_decimal_cuando_la_unidad_es_und_sin_guardar_nada() {
        Articulo articulo = Articulo.nuevo(TipoArticulo.MATERIA_PRIMA, "MP-00003", "Tornillos", null, "und");
        when(articuloRepository.findBloqueadoByCodigo("MP-00003")).thenReturn(Optional.of(articulo));

        var command = new RegistrarIngresoCompraMateriasPrimasCommand(
                "MP-00003", "2.5", fechaHoy, "FAC-1", "Proveedor", "10000");

        assertThatThrownBy(() -> servicio.registrar(command))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("La Cantidad debe ser un número entero");
        assertThat(articulo.getExistencias()).isEqualByComparingTo("0");
        verify(movimientoRepository, never()).save(any());
    }
}
