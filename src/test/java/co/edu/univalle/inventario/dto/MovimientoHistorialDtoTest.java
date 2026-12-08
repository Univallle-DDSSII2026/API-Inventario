package co.edu.univalle.inventario.dto;

import static org.assertj.core.api.Assertions.assertThat;

import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.Movimiento;
import co.edu.univalle.inventario.model.TipoArticulo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MovimientoHistorialDtoTest {

    private static final LocalDate FECHA = LocalDate.of(2026, 12, 2);
    private final Articulo articulo = Articulo.nuevo(TipoArticulo.MATERIA_PRIMA, "MP-00001", "Acero", null, "kg");

    @Test
    void deberia_mostrar_proveedor_y_costo_en_un_ingreso_por_compra() {
        Movimiento compra = Movimiento.ingresoCompra(articulo, new BigDecimal("12.50"), FECHA, "FAC-2026-001",
                "Aceros del Valle S.A.", new BigDecimal("8500.5"));

        assertThat(MovimientoHistorialDto.de(compra)).isEqualTo(new MovimientoHistorialDto(
                "02/12/2026", "Ingreso", "Compra", "FAC-2026-001", new BigDecimal("12.5"),
                "Aceros del Valle S.A.", new BigDecimal("8500.50")));
    }

    @Test
    void deberia_dejar_vacios_proveedor_y_costo_en_un_ingreso_por_fabricacion() {
        Movimiento fabricacion = Movimiento.ingresoFabricacion(articulo, new BigDecimal("6.00"), FECHA, "FAB-1");

        assertThat(MovimientoHistorialDto.de(fabricacion)).isEqualTo(new MovimientoHistorialDto(
                "02/12/2026", "Ingreso", "Fabricación", "FAB-1", new BigDecimal("6"), null, null));
    }

    @Test
    void deberia_dejar_vacios_proveedor_y_costo_en_las_salidas() {
        UUID solicitud = UUID.randomUUID();
        Movimiento pedido = Movimiento.salidaPedido(articulo, new BigDecimal("1.25"), FECHA, "PED-7", solicitud);
        Movimiento consumo = Movimiento.salidaFabricacion(articulo, new BigDecimal("2"), FECHA, "FAB-2", solicitud);

        assertThat(MovimientoHistorialDto.de(pedido)).isEqualTo(new MovimientoHistorialDto(
                "02/12/2026", "Salida", "Pedido", "PED-7", new BigDecimal("1.25"), null, null));
        assertThat(MovimientoHistorialDto.de(consumo)).isEqualTo(new MovimientoHistorialDto(
                "02/12/2026", "Salida", "Fabricación", "FAB-2", new BigDecimal("2"), null, null));
    }

    @Test
    void deberia_mostrar_cantidades_con_ceros_finales_sin_notacion_cientifica() {
        Movimiento grande = Movimiento.ingresoFabricacion(articulo, new BigDecimal("100"), FECHA, "FAB-3");
        Movimiento enorme = Movimiento.ingresoFabricacion(articulo, new BigDecimal("1E+3"), FECHA, "FAB-4");

        assertThat(MovimientoHistorialDto.de(grande).cantidad().toString()).isEqualTo("100");
        assertThat(MovimientoHistorialDto.de(enorme).cantidad().toString()).isEqualTo("1000");
    }
}
