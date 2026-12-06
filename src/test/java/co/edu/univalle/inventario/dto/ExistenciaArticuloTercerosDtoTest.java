package co.edu.univalle.inventario.dto;

import static org.assertj.core.api.Assertions.assertThat;

import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.TipoArticulo;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ExistenciaArticuloTercerosDtoTest {

    @Test
    void deberia_conservar_los_datos_y_una_cantidad_mayor_que_long() {
        Articulo articulo = Articulo.nuevo(TipoArticulo.ARTICULO_TERCEROS, "AT-00001", "Piñón", "Repuesto");
        BigDecimal saldo = new BigDecimal("9223372036854775808.00");
        articulo.incrementarExistencias(saldo);

        var fila = ExistenciaArticuloTercerosDto.de(articulo);

        assertThat(fila).isEqualTo(new ExistenciaArticuloTercerosDto(
                "AT-00001", "Piñón", "Repuesto", new BigDecimal("9223372036854775808"), "Normal"));
        assertThat(articulo.getExistencias()).isEqualByComparingTo(saldo);
        assertThat(articulo.getExistencias().scale()).isEqualTo(saldo.scale());
    }

    @ParameterizedTest
    @CsvSource({"0.00, 0, 0, Normal", "17.99, 18, 17, Stock bajo", "18.00, 18, 18, Normal",
        "18.99, 18, 18, Normal", "19.00, 18, 19, Normal"})
    void deberia_representar_el_saldo_con_escala_cero_y_conservar_el_estado(
            String saldoOriginal, String umbral, String saldoMostrado, String estado) {
        Articulo articulo = Articulo.nuevo(TipoArticulo.ARTICULO_TERCEROS, "AT-00002", "Cadena", null);
        BigDecimal saldo = new BigDecimal(saldoOriginal);
        articulo.incrementarExistencias(saldo);
        articulo.definirUmbral(new BigDecimal(umbral));

        var fila = ExistenciaArticuloTercerosDto.de(articulo);

        assertThat(fila.descripcion()).isNull();
        assertThat(fila.existencias().scale()).isZero();
        assertThat(fila.existencias()).isEqualByComparingTo(saldoMostrado);
        assertThat(fila.estadoExistencias()).isEqualTo(estado);
        assertThat(articulo.getExistencias()).isEqualByComparingTo(saldo);
        assertThat(articulo.getExistencias().scale()).isEqualTo(saldo.scale());
    }
}
