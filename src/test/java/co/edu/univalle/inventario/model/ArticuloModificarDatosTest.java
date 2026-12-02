package co.edu.univalle.inventario.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * Prueba que modificar los datos descriptivos de un artículo (HU_CUTIT_10, criterio 10) no toca nada más.
 */
class ArticuloModificarDatosTest {

    @Test
    void deberia_reemplazar_nombre_y_descripcion_y_conservar_todo_lo_demas() {
        // Arrange
        Articulo articulo = Articulo.nuevo(TipoArticulo.MATERIA_PRIMA, "MP-00010", "Acero", "Barra", "kg");
        articulo.incrementarExistencias(new BigDecimal("12.5"));
        articulo.definirUmbral(new BigDecimal("4"));

        // Act
        articulo.modificarDatos("Acero inoxidable", "Barra de 1 m");

        // Assert
        assertThat(articulo.getNombre()).isEqualTo("Acero inoxidable");
        assertThat(articulo.getDescripcion()).isEqualTo("Barra de 1 m");
        assertThat(articulo.getCodigo()).isEqualTo("MP-00010");
        assertThat(articulo.getTipo()).isEqualTo(TipoArticulo.MATERIA_PRIMA);
        assertThat(articulo.getUnidadMedida()).isEqualTo("kg");
        assertThat(articulo.getExistencias()).isEqualByComparingTo("12.5");
        assertThat(articulo.getUmbralMinimo()).isEqualByComparingTo("4");
    }

    @Test
    void deberia_dejar_la_descripcion_vacia_si_se_recibe_null() {
        // Arrange
        Articulo articulo = Articulo.nuevo(TipoArticulo.PRODUCTO_TERMINADO, "PT-00010", "Cadena", "Con guía");

        // Act
        articulo.modificarDatos("Cadena reforzada", null);

        // Assert
        assertThat(articulo.getDescripcion()).isNull();
    }
}
