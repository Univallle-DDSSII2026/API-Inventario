package co.edu.univalle.inventario.validator;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import co.edu.univalle.inventario.exception.NombreDuplicadoException;
import co.edu.univalle.inventario.exception.SolicitudInvalidaException;
import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.TipoArticulo;
import co.edu.univalle.inventario.repository.ArticuloRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Prueba los criterios 2 y 9 de HU_CUTIT_10 en el Validator. No necesita base de datos: el repositorio es un doble.
 */
class ArticuloValidatorModificacionTest {

    private final ArticuloRepository repositorio = mock(ArticuloRepository.class);
    private final ArticuloValidator validator = new ArticuloValidator(repositorio);

    private static Articulo articuloConId(long id) {
        Articulo articulo = Articulo.nuevo(TipoArticulo.PRODUCTO_TERMINADO, "PT-00001", "Cadena", null);
        ReflectionTestUtils.setField(articulo, "id", id);
        return articulo;
    }

    @Test
    void deberia_exigir_el_codigo_del_articulo() {
        assertThatThrownBy(() -> validator.validarCodigoObligatorio(null))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El campo Código del artículo es obligatorio");
        assertThatThrownBy(() -> validator.validarCodigoObligatorio("  "))
                .hasMessage("El campo Código del artículo es obligatorio");
        assertThatCode(() -> validator.validarCodigoObligatorio("PT-00001")).doesNotThrowAnyException();
    }

    @Test
    void deberia_rechazar_el_nombre_que_ya_usa_otro_articulo() {
        // Arrange
        when(repositorio.existsByNombreIgnoreCaseAndIdNot("Motosierra", 7L)).thenReturn(true);

        // Act & Assert
        assertThatThrownBy(() -> validator.validarNombreModificado(articuloConId(7L), "Motosierra"))
                .isInstanceOf(NombreDuplicadoException.class)
                .hasMessage("Ya existe un artículo con el nombre Motosierra");
    }

    @Test
    void deberia_aceptar_el_nombre_que_no_usa_ningun_otro_articulo() {
        // Arrange
        when(repositorio.existsByNombreIgnoreCaseAndIdNot("Motosierra", 7L)).thenReturn(false);

        // Act & Assert
        assertThatCode(() -> validator.validarNombreModificado(articuloConId(7L), "Motosierra"))
                .doesNotThrowAnyException();
    }
}
