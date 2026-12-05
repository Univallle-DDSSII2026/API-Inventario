package co.edu.univalle.inventario.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.TipoArticulo;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Prueba cómo se arma el evento que se envía a Notificaciones: tipo, redondeo a enteros, límites y JSON.
 */
class NotificacionStockTest {

    private static Articulo articulo(TipoArticulo tipo, String nombre, String existencias, String umbral) {
        Articulo articulo = Articulo.nuevo(tipo, "MP-00001", nombre, null, "kg");
        ReflectionTestUtils.setField(articulo, "existencias", new BigDecimal(existencias));
        ReflectionTestUtils.setField(articulo, "umbralMinimo", new BigDecimal(umbral));
        return articulo;
    }

    @Test
    void deberia_usar_stock_bajo_producto_solo_para_productos_terminados() {
        assertThat(NotificacionStock.desde(articulo(TipoArticulo.PRODUCTO_TERMINADO, "Cadena", "1", "5"),
                EventoStock.DETECTADA).tipo()).isEqualTo("STOCK_BAJO_PRODUCTO");
        assertThat(NotificacionStock.desde(articulo(TipoArticulo.MATERIA_PRIMA, "Acero", "1", "5"),
                EventoStock.DETECTADA).tipo()).isEqualTo("STOCK_BAJO_INSUMO");
        assertThat(NotificacionStock.desde(articulo(TipoArticulo.ARTICULO_TERCEROS, "Motosierra", "1", "5"),
                EventoStock.DETECTADA).tipo()).isEqualTo("STOCK_BAJO_INSUMO");
    }

    @Test
    void deberia_redondear_hacia_abajo_las_existencias_y_el_umbral_decimales() {
        NotificacionStock n = NotificacionStock.desde(articulo(TipoArticulo.MATERIA_PRIMA, "Acero", "75.25", "12.5"),
                EventoStock.DETECTADA);

        assertThat(n.stockActual()).isEqualTo(75);
        assertThat(n.stockMinimo()).isEqualTo(12);
    }

    @Test
    void deberia_limitar_los_valores_al_maximo_del_contrato() {
        NotificacionStock n = NotificacionStock.desde(
                articulo(TipoArticulo.MATERIA_PRIMA, "Acero", "9999999.9", "0"), EventoStock.REPUESTO);

        assertThat(n.stockActual()).isEqualTo(NotificacionStock.MAXIMO_STOCK);
        assertThat(n.stockMinimo()).isZero();
    }

    @Test
    void deberia_cortar_el_nombre_a_100_caracteres() {
        NotificacionStock n = NotificacionStock.desde(
                articulo(TipoArticulo.MATERIA_PRIMA, "a".repeat(150), "1", "5"), EventoStock.DETECTADA);

        assertThat(n.nombre()).hasSize(100);
    }

    @Test
    void deberia_generar_el_json_del_contrato() {
        NotificacionStock n = NotificacionStock.desde(articulo(TipoArticulo.MATERIA_PRIMA, "Acero", "4", "10"),
                EventoStock.DETECTADA);

        assertThat(n.aJson()).isEqualTo("{\"tipo\":\"STOCK_BAJO_INSUMO\",\"evento\":\"DETECTADA\","
                + "\"productoId\":\"MP-00001\",\"nombre\":\"Acero\",\"stockActual\":4,\"stockMinimo\":10}");
    }

    @Test
    void deberia_escapar_comillas_barras_y_saltos_de_linea_en_el_nombre() {
        NotificacionStock n = new NotificacionStock("STOCK_BAJO_INSUMO", EventoStock.DETECTADA, "MP-00001",
                "Acero \"304\" \\ \n\t\u0001", 1, 2);

        assertThat(n.aJson()).contains("\"nombre\":\"Acero \\\"304\\\" \\\\ \\n\\t\\u0001\"");
    }
}
