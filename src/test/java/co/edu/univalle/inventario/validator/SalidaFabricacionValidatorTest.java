package co.edu.univalle.inventario.validator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import co.edu.univalle.inventario.exception.SolicitudInvalidaException;
import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.TipoArticulo;
import co.edu.univalle.inventario.repository.ArticuloRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SalidaFabricacionValidatorTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 1);

    private SalidaFabricacionValidator validator;
    private Articulo materiaPrimaKg;
    private Articulo materiaPrimaUnidades;
    private Articulo articuloTerceros;
    private Articulo productoTerminado;

    @BeforeEach
    void preparar() {
        IngresoFabricacionValidator ingresoValidator = new IngresoFabricacionValidator(
                new ArticuloValidator(mock(ArticuloRepository.class)));
        IngresoCompraMateriasPrimasValidator materiaPrimaValidator = new IngresoCompraMateriasPrimasValidator(
                new IngresoCompraTercerosValidator(ingresoValidator));
        validator = new SalidaFabricacionValidator(ingresoValidator, materiaPrimaValidator,
                new SalidaPedidoProductosTerminadosValidator(ingresoValidator));

        materiaPrimaKg = Articulo.nuevo(TipoArticulo.MATERIA_PRIMA, "MP-00001", "Acero", null, "kg");
        materiaPrimaUnidades = Articulo.nuevo(TipoArticulo.MATERIA_PRIMA, "MP-00002", "Tornillos", null, "und");
        articuloTerceros = Articulo.nuevo(TipoArticulo.ARTICULO_TERCEROS, "AT-00001", "Motosierra", null);
        productoTerminado = Articulo.nuevo(TipoArticulo.PRODUCTO_TERMINADO, "PT-00001", "Cadena", null);
    }

    @Test
    void deberia_validar_cabecera_y_limites_de_lineas_validos() {
        assertThatCode(() -> validator.validarObligatoriosCabecera("OF-001", "01/12/2026"))
                .doesNotThrowAnyException();
        assertThat(validator.validarReferencia("R".repeat(30))).hasSize(30);
        assertThat(validator.validarFecha("01/12/2026", HOY)).isEqualTo(HOY);
        assertThat(validator.validarFecha("01/11/2026", HOY)).isEqualTo(HOY.minusDays(30));
        assertThatCode(() -> validator.validarCantidadLineas(Collections.nCopies(50, "linea")))
                .doesNotThrowAnyException();
    }

    @Test
    void deberia_rechazar_cabecera_vacia_o_invalida() {
        assertThatThrownBy(() -> validator.validarObligatoriosCabecera("  ", "01/12/2026"))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El campo Referencia de fabricación es obligatorio");
        assertThatThrownBy(() -> validator.validarObligatoriosCabecera("OF-001", null))
                .hasMessage("El campo Fecha es obligatorio");
        assertThatThrownBy(() -> validator.validarReferencia("R".repeat(31)))
                .hasMessage("El campo Referencia de fabricación no puede superar 30 caracteres");
        assertThatThrownBy(() -> validator.validarFecha("32/12/2026", HOY))
                .hasMessage("La Fecha no tiene el formato DD/MM/AAAA");
        assertThatThrownBy(() -> validator.validarFecha("02/12/2026", HOY))
                .hasMessage("La Fecha no puede ser posterior a la fecha actual");
        assertThatThrownBy(() -> validator.validarFecha("31/10/2026", HOY))
                .hasMessage("La Fecha no puede tener más de 30 días de antigüedad");
    }

    @Test
    void deberia_rechazar_cero_y_mas_de_50_lineas() {
        assertThatThrownBy(() -> validator.validarCantidadLineas(Collections.emptyList()))
                .hasMessage("Debe incluir al menos un artículo");
        assertThatThrownBy(() -> validator.validarCantidadLineas(Collections.nCopies(51, "linea")))
                .hasMessage("La solicitud supera el máximo de 50 líneas");
    }

    @Test
    void deberia_rechazar_lineas_vacias_formato_inexistente_y_duplicadas() {
        assertThatThrownBy(() -> validator.validarObligatoriosLinea(2, " ", "1"))
                .hasMessage("Línea 2: el campo Código del artículo es obligatorio");
        assertThatThrownBy(() -> validator.validarObligatoriosLinea(3, "MP-00001", null))
                .hasMessage("Línea 3: el campo Cantidad es obligatorio");
        assertThatThrownBy(() -> validator.validarCodigoLinea(4, "MP-1"))
                .hasMessage("Línea 4: el Código del artículo no tiene el formato XX-00000");
        assertThatThrownBy(() -> validator.exigirArticuloExistente(5, "MP-99999", null))
                .hasMessage("Línea 5: no existe un artículo con el código MP-99999");
        assertThatThrownBy(() -> validator.validarNoDuplicadoLinea(6, "MP-00001", 1))
                .hasMessage("Línea 6: el artículo MP-00001 ya está en la línea 1");
        assertThat(validator.validarCodigoLinea(1, " MP-00001 ")).isEqualTo("MP-00001");
    }

    @Test
    void deberia_aceptar_materias_primas_y_articulos_de_terceros_y_rechazar_productos_terminados() {
        assertThatCode(() -> validator.validarTipoLinea(1, materiaPrimaKg)).doesNotThrowAnyException();
        assertThatCode(() -> validator.validarTipoLinea(1, articuloTerceros)).doesNotThrowAnyException();
        assertThatThrownBy(() -> validator.validarTipoLinea(7, productoTerminado))
                .hasMessage("Línea 7: el artículo PT-00001 no es una materia prima ni un artículo de terceros");
    }

    @Test
    void deberia_exigir_cantidad_entera_mayor_o_igual_a_1_en_articulos_de_terceros_y_materias_primas_und() {
        assertThat(validator.validarCantidadLinea(1, articuloTerceros, "5")).isEqualByComparingTo("5");
        assertThat(validator.validarCantidadLinea(1, articuloTerceros, "5.0")).isEqualByComparingTo("5");
        assertThat(validator.validarCantidadLinea(1, materiaPrimaUnidades, "40")).isEqualByComparingTo("40");

        assertThatThrownBy(() -> validator.validarCantidadLinea(2, articuloTerceros, "abc"))
                .hasMessage("Línea 2: la Cantidad debe ser un valor numérico");
        assertThatThrownBy(() -> validator.validarCantidadLinea(3, articuloTerceros, "1.5"))
                .hasMessage("Línea 3: la Cantidad debe ser un número entero");
        assertThatThrownBy(() -> validator.validarCantidadLinea(4, articuloTerceros, "0"))
                .hasMessage("Línea 4: la Cantidad debe ser mayor o igual a 1");
        assertThatThrownBy(() -> validator.validarCantidadLinea(5, materiaPrimaUnidades, "2.5"))
                .hasMessage("Línea 5: la Cantidad debe ser un número entero");
        assertThatThrownBy(() -> validator.validarCantidadLinea(6, materiaPrimaUnidades, "0"))
                .hasMessage("Línea 6: la Cantidad debe ser mayor o igual a 1");
    }

    @Test
    void deberia_admitir_hasta_2_decimales_en_materias_primas_con_otra_unidad() {
        assertThat(validator.validarCantidadLinea(1, materiaPrimaKg, "12.5")).isEqualByComparingTo("12.5");
        assertThat(validator.validarCantidadLinea(1, materiaPrimaKg, "0.01")).isEqualByComparingTo("0.01");
        assertThat(validator.validarCantidadLinea(1, materiaPrimaKg, "7")).isEqualByComparingTo("7");

        assertThatThrownBy(() -> validator.validarCantidadLinea(2, materiaPrimaKg, "abc"))
                .hasMessage("Línea 2: la Cantidad debe ser un valor numérico");
        assertThatThrownBy(() -> validator.validarCantidadLinea(3, materiaPrimaKg, "12.345"))
                .hasMessage("Línea 3: la Cantidad admite máximo 2 decimales");
        assertThatThrownBy(() -> validator.validarCantidadLinea(4, materiaPrimaKg, "0"))
                .hasMessage("Línea 4: la Cantidad debe ser mayor o igual a 0,01");
    }

    @Test
    void deberia_rechazar_cantidades_que_no_caben_en_el_almacenamiento_exacto() {
        assertThatThrownBy(() -> validator.validarCantidadLinea(1, articuloTerceros, "1E+200000"))
                .hasMessage("Línea 1: la cantidad o las existencias resultantes exceden la capacidad de "
                        + "almacenamiento exacto");
    }

    @Test
    void deberia_rechazar_cantidad_mayor_a_las_existencias_y_aceptar_la_igual() {
        articuloTerceros.incrementarExistencias(new BigDecimal("8"));

        assertThatCode(() -> validator.validarExistenciasLinea(1, articuloTerceros, new BigDecimal("8")))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> validator.validarExistenciasLinea(2, articuloTerceros, new BigDecimal("20")))
                .hasMessage("Línea 2: la cantidad solicitada (20) supera las existencias (8) del artículo AT-00001");
    }
}