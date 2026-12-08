package co.edu.univalle.inventario.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.Movimiento;
import co.edu.univalle.inventario.model.TipoArticulo;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Prueba el contenido de la notificación de stock bajo (HU_CUTIT_17, criterio 2).
 */
class ContenidoStockBajoTest {

    private static final Instant HORA_SALIDA = Instant.parse("2026-12-07T23:49:05Z");

    private static Articulo articulo(TipoArticulo tipo, String codigo, String nombre, String unidad,
            String existencias, String umbral) {
        Articulo articulo = Articulo.nuevo(tipo, codigo, nombre, null, unidad);
        articulo.incrementarExistencias(new BigDecimal(existencias));
        articulo.definirUmbral(new BigDecimal(umbral));
        return articulo;
    }

    private static Movimiento salida(Articulo articulo, String origen, String referencia) {
        Movimiento movimiento = origen.equals("Pedido")
                ? Movimiento.salidaPedido(articulo, BigDecimal.ONE, LocalDate.of(2026, 12, 7), referencia,
                        UUID.randomUUID())
                : Movimiento.salidaFabricacion(articulo, BigDecimal.ONE, LocalDate.of(2026, 12, 7), referencia,
                        UUID.randomUUID());
        ReflectionTestUtils.setField(movimiento, "fechaRegistro", HORA_SALIDA);
        return movimiento;
    }

    @Test
    void deberia_incluir_todos_los_campos_de_una_materia_prima() {
        Articulo acero = articulo(TipoArticulo.MATERIA_PRIMA, "MP-00001", "Acero templado", "kg", "61.50", "70");

        ContenidoStockBajo contenido = ContenidoStockBajo.desde(acero, salida(acero, "Fabricación", "OF-2026-01"));

        assertThat(contenido.codigo()).isEqualTo("MP-00001");
        assertThat(contenido.nombre()).isEqualTo("Acero templado");
        assertThat(contenido.tipo()).isEqualTo("Materia prima");
        assertThat(contenido.unidadMedida()).isEqualTo("kg");
        assertThat(contenido.existencias()).isEqualByComparingTo("61.5");
        assertThat(contenido.umbralMinimo()).isEqualByComparingTo("70");
        assertThat(contenido.faltante()).isEqualByComparingTo("8.5");
        assertThat(contenido.origen()).isEqualTo("Fabricación");
        assertThat(contenido.referencia()).isEqualTo("OF-2026-01");
        assertThat(contenido.fechaHora()).isEqualTo("07/12/2026 18:49:05");
    }

    @Test
    void deberia_armar_el_mensaje_con_el_formato_del_criterio_2() {
        Articulo acero = articulo(TipoArticulo.MATERIA_PRIMA, "MP-00001", "Acero templado", "kg", "61.50", "70");

        ContenidoStockBajo contenido = ContenidoStockBajo.desde(acero, salida(acero, "Fabricación", "OF-2026-01"));

        assertThat(contenido.mensaje()).isEqualTo(
                "Stock bajo: el artículo MP-00001 – Acero templado quedó con 61.5 y su umbral mínimo es 70. "
                        + "Faltante: 8.5");
    }

    @Test
    void no_deberia_incluir_unidad_de_medida_en_productos_terminados_ni_en_articulos_de_terceros() {
        Articulo cadena = articulo(TipoArticulo.PRODUCTO_TERMINADO, "PT-00001", "Cadena Ripit 5000", null, "4", "5");
        Articulo motosierra = articulo(TipoArticulo.ARTICULO_TERCEROS, "AT-00001", "Motosierra", null, "2", "5");

        ContenidoStockBajo producto = ContenidoStockBajo.desde(cadena, salida(cadena, "Pedido", "PED-1"));
        ContenidoStockBajo tercero = ContenidoStockBajo.desde(motosierra, salida(motosierra, "Fabricación", "OF-1"));

        assertThat(producto.unidadMedida()).isNull();
        assertThat(producto.tipo()).isEqualTo("Producto terminado");
        assertThat(producto.origen()).isEqualTo("Pedido");
        assertThat(producto.aJson()).doesNotContain("unidadMedida");
        assertThat(tercero.unidadMedida()).isNull();
        assertThat(tercero.tipo()).isEqualTo("Artículo de terceros");
        assertThat(tercero.faltante()).isEqualByComparingTo("3");
    }

    @Test
    void deberia_generar_un_json_con_los_campos_y_el_rol_destino() {
        Articulo acero = articulo(TipoArticulo.MATERIA_PRIMA, "MP-00001", "Acero templado", "kg", "61.50", "70");

        String json = ContenidoStockBajo.desde(acero, salida(acero, "Pedido", "PED-9")).aJson();

        assertThat(json).startsWith("{").endsWith("}")
                .contains("\"rolDestino\":\"Supervisor de producción\"")
                .contains("\"codigo\":\"MP-00001\"")
                .contains("\"nombre\":\"Acero templado\"")
                .contains("\"tipo\":\"Materia prima\"")
                .contains("\"unidadMedida\":\"kg\"")
                .contains("\"existencias\":61.5")
                .contains("\"umbralMinimo\":70")
                .contains("\"faltante\":8.5")
                .contains("\"origenSalida\":\"Pedido\"")
                .contains("\"referencia\":\"PED-9\"")
                .contains("\"fechaHoraSalida\":\"07/12/2026 18:49:05\"")
                .contains("\"mensaje\":\"Stock bajo: el artículo MP-00001 – Acero templado quedó con 61.5");
    }

    @Test
    void deberia_escribir_ceros_y_escapar_las_comillas_del_nombre() {
        Articulo agotado = articulo(TipoArticulo.PRODUCTO_TERMINADO, "PT-00002", "Cuchilla \"Ripit\"", null, "0", "5");

        ContenidoStockBajo contenido = ContenidoStockBajo.desde(agotado, salida(agotado, "Pedido", "PED-2"));

        assertThat(contenido.mensaje()).contains("quedó con 0 y su umbral mínimo es 5. Faltante: 5");
        assertThat(contenido.aJson()).contains("\"nombre\":\"Cuchilla \\\"Ripit\\\"\"").contains("\"existencias\":0");
    }
}
