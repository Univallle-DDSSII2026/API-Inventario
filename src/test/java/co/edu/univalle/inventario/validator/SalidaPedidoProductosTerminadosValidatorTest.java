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
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SalidaPedidoProductosTerminadosValidatorTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 1);

    private SalidaPedidoProductosTerminadosValidator validator;

    @BeforeEach
    void preparar() {
        IngresoFabricacionValidator ingresoValidator = new IngresoFabricacionValidator(
            new ArticuloValidator(mock(ArticuloRepository.class)));
        validator = new SalidaPedidoProductosTerminadosValidator(ingresoValidator);
    }

    @Test
    void deberia_validar_cabecera_y_limites_de_lineas_validos() {
        assertThatCode(() -> validator.validarObligatoriosCabecera("PED-001", "01/12/2026"))
                .doesNotThrowAnyException();
        assertThat(validator.validarReferenciaPedido("R".repeat(30))).hasSize(30);
        assertThat(validator.validarFecha("01/12/2026", HOY)).isEqualTo(HOY);
        assertThat(validator.validarFecha("01/11/2026", HOY)).isEqualTo(HOY.minusDays(30));
        assertThatCode(() -> validator.validarCantidadLineas(Collections.nCopies(50, "linea")))
                .doesNotThrowAnyException();
    }

    @Test
    void deberia_rechazar_cabecera_vacia_o_invalida() {
        assertThatThrownBy(() -> validator.validarObligatoriosCabecera("  ", "01/12/2026"))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El campo Referencia del pedido es obligatorio");

        assertThatThrownBy(() -> validator.validarObligatoriosCabecera("PED-001", null))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El campo Fecha es obligatorio");

        assertThatThrownBy(() -> validator.validarReferenciaPedido(12345))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El campo Referencia del pedido debe ser texto");

        assertThatThrownBy(() -> validator.validarReferenciaPedido("R".repeat(31)))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El campo Referencia del pedido no puede superar 30 caracteres");

        assertThatThrownBy(() -> validator.validarFecha("31/02/2026", HOY))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("La Fecha no tiene el formato DD/MM/AAAA");

        assertThatThrownBy(() -> validator.validarFecha("02/12/2026", HOY))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("La Fecha no puede ser posterior a la fecha actual");

        assertThatThrownBy(() -> validator.validarFecha("31/10/2026", HOY))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("La Fecha no puede tener más de 30 días de antigüedad");
    }

    @Test
    void deberia_rechazar_cantidad_de_lineas_fuera_de_rango() {
        assertThatThrownBy(() -> validator.validarCantidadLineas(null))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("Debe incluir al menos un artículo");

        assertThatThrownBy(() -> validator.validarCantidadLineas(List.of()))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("Debe incluir al menos un artículo");

        assertThatThrownBy(() -> validator.validarCantidadLineas(Collections.nCopies(51, "linea")))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("La solicitud supera el máximo de 50 líneas");
    }

    @Test
    void deberia_validar_reglas_de_linea_con_mensajes_exactos() {
        Articulo pt = Articulo.nuevo(TipoArticulo.PRODUCTO_TERMINADO, "PT-00001", "Cadena", null);
        pt.incrementarExistencias(new BigDecimal("10"));
        Articulo sinStock = Articulo.nuevo(TipoArticulo.PRODUCTO_TERMINADO, "PT-00002", "Cuchilla", null);
        Articulo mp = Articulo.nuevo(TipoArticulo.MATERIA_PRIMA, "MP-00001", "Acero", null, "kg");

        assertThat(validator.validarCodigoLinea(1, " PT-00001 ")).isEqualTo("PT-00001");
        assertThat(validator.exigirArticuloExistente(1, "PT-00001", pt)).isSameAs(pt);
        assertThatCode(() -> validator.validarTipoLinea(1, pt)).doesNotThrowAnyException();
        assertThat(validator.validarCantidadLinea(1, "5")).isEqualByComparingTo("5");
        assertThatCode(() -> validator.validarExistenciasLinea(1, pt, new BigDecimal("10")))
                .doesNotThrowAnyException();
        assertThatCode(() -> validator.validarNoDuplicadoLinea(1, "PT-00001", null))
                .doesNotThrowAnyException();

        assertThatThrownBy(() -> validator.validarObligatoriosLinea(1, " ", "5"))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("Línea 1: el campo Código del artículo es obligatorio");

        assertThatThrownBy(() -> validator.validarObligatoriosLinea(2, "PT-00001", null))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("Línea 2: el campo Cantidad es obligatorio");

        assertThatThrownBy(() -> validator.validarCodigoLinea(3, "PT-12"))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("Línea 3: el Código del artículo no tiene el formato XX-00000");

        assertThatThrownBy(() -> validator.exigirArticuloExistente(4, "PT-99999", null))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("Línea 4: no existe un artículo con el código PT-99999");

        assertThatThrownBy(() -> validator.validarTipoLinea(5, mp))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("Línea 5: el artículo MP-00001 no es un producto terminado");

        assertThatThrownBy(() -> validator.validarCantidadLinea(6, "abc"))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("Línea 6: la Cantidad debe ser un valor numérico");

        assertThatThrownBy(() -> validator.validarCantidadLinea(7, "2.5"))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("Línea 7: la Cantidad debe ser un número entero");

        assertThatThrownBy(() -> validator.validarCantidadLinea(8, "0"))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("Línea 8: la Cantidad debe ser mayor o igual a 1");

        assertThatThrownBy(() -> validator.validarExistenciasLinea(9, pt, new BigDecimal("11")))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("Línea 9: la cantidad solicitada (11) supera las existencias (10) del artículo PT-00001");

        assertThatThrownBy(() -> validator.validarExistenciasLinea(10, sinStock, new BigDecimal("1")))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("Línea 10: la cantidad solicitada (1) supera las existencias (0) del artículo PT-00002");

        assertThatThrownBy(() -> validator.validarNoDuplicadoLinea(11, "PT-00001", 1))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("Línea 11: el artículo PT-00001 ya está en la línea 1");
    }

    @Test
    void deberia_validar_tipo_esperado_para_salidas_de_terceros() {
        Articulo at = Articulo.nuevo(TipoArticulo.ARTICULO_TERCEROS, "AT-00001", "Tercero", null);
        Articulo pt = Articulo.nuevo(TipoArticulo.PRODUCTO_TERMINADO, "PT-00001", "Producto", null);

        validator.validarTipoLinea(1, at, TipoArticulo.ARTICULO_TERCEROS);
        assertThatThrownBy(() -> validator.validarTipoLinea(2, pt, TipoArticulo.ARTICULO_TERCEROS))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("Línea 2: el artículo PT-00001 no es un artículo de terceros");
    }
}
