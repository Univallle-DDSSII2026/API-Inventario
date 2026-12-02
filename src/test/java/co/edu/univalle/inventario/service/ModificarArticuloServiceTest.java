package co.edu.univalle.inventario.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.univalle.inventario.command.ModificarArticuloCommand;
import co.edu.univalle.inventario.exception.ArticuloNoEncontradoException;
import co.edu.univalle.inventario.exception.NombreDuplicadoException;
import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.TipoArticulo;
import co.edu.univalle.inventario.repository.ArticuloRepository;
import co.edu.univalle.inventario.repository.ConsecutivoRepository;
import co.edu.univalle.inventario.validator.ArticuloValidator;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Prueba de ArticuloService.modificar (HU_CUTIT_10) con dobles de Mockito: qué pasa con la descripción cuando no se
 * envía o se envía vacía, el código con espacios, el artículo que no existe y una modificación simultánea que el índice
 * único de la base de datos rechaza. No necesita base de datos.
 */
@ExtendWith(MockitoExtension.class)
class ModificarArticuloServiceTest {

    @Mock
    private ArticuloRepository articuloRepository;

    @Mock
    private ConsecutivoRepository consecutivoRepository;

    @Mock
    private ArticuloValidator articuloValidator;

    @InjectMocks
    private ArticuloService articuloService;

    private Articulo articulo;

    @BeforeEach
    void preparar() {
        articulo = Articulo.nuevo(TipoArticulo.PRODUCTO_TERMINADO, "PT-00001", "Cadena vieja", "Descripción vieja");
    }

    @Test
    void deberia_reemplazar_el_nombre_y_la_descripcion() {
        // Arrange
        when(articuloRepository.findBloqueadoByCodigo("PT-00001")).thenReturn(Optional.of(articulo));
        when(articuloRepository.saveAndFlush(any(Articulo.class))).thenAnswer(llamada -> llamada.getArgument(0));

        // Act
        Articulo modificado = articuloService.modificar(
                new ModificarArticuloCommand("PT-00001", "Cadena nueva", "Descripción nueva"));

        // Assert
        assertThat(modificado.getNombre()).isEqualTo("Cadena nueva");
        assertThat(modificado.getDescripcion()).isEqualTo("Descripción nueva");
    }

    @Test
    void deberia_conservar_la_descripcion_si_no_se_envia() {
        // Arrange
        when(articuloRepository.findBloqueadoByCodigo("PT-00001")).thenReturn(Optional.of(articulo));
        when(articuloRepository.saveAndFlush(any(Articulo.class))).thenAnswer(llamada -> llamada.getArgument(0));

        // Act
        Articulo modificado = articuloService.modificar(new ModificarArticuloCommand("PT-00001", "Cadena nueva", null));

        // Assert
        assertThat(modificado.getNombre()).isEqualTo("Cadena nueva");
        assertThat(modificado.getDescripcion()).isEqualTo("Descripción vieja");
    }

    @Test
    void deberia_borrar_la_descripcion_si_se_envia_vacia() {
        // Arrange
        when(articuloRepository.findBloqueadoByCodigo("PT-00001")).thenReturn(Optional.of(articulo));
        when(articuloRepository.saveAndFlush(any(Articulo.class))).thenAnswer(llamada -> llamada.getArgument(0));

        // Act
        Articulo modificado = articuloService.modificar(new ModificarArticuloCommand("PT-00001", "Cadena nueva", ""));

        // Assert
        assertThat(modificado.getDescripcion()).isNull();
    }

    @Test
    void deberia_buscar_el_articulo_sin_los_espacios_del_codigo() {
        // Arrange
        when(articuloRepository.findBloqueadoByCodigo("PT-00001")).thenReturn(Optional.of(articulo));
        when(articuloRepository.saveAndFlush(any(Articulo.class))).thenAnswer(llamada -> llamada.getArgument(0));

        // Act
        Articulo modificado = articuloService.modificar(
                new ModificarArticuloCommand(" PT-00001 ", "Cadena nueva", null));

        // Assert
        assertThat(modificado.getCodigo()).isEqualTo("PT-00001");
    }

    @Test
    void deberia_responder_que_no_existe_y_no_guardar_nada_si_el_codigo_no_corresponde_a_un_articulo() {
        // Arrange
        when(articuloRepository.findBloqueadoByCodigo("PT-99999")).thenReturn(Optional.empty());

        // Act & Assert
        assertThatThrownBy(() -> articuloService.modificar(new ModificarArticuloCommand("PT-99999", "Cadena", null)))
                .isInstanceOf(ArticuloNoEncontradoException.class)
                .hasMessage("No existe un artículo con el código PT-99999");
        verify(articuloRepository, never()).saveAndFlush(any(Articulo.class));
    }

    @Test
    void deberia_responder_nombre_duplicado_si_el_indice_unico_rechaza_una_modificacion_simultanea() {
        // Arrange
        when(articuloRepository.findBloqueadoByCodigo("PT-00001")).thenReturn(Optional.of(articulo));
        when(articuloRepository.saveAndFlush(any(Articulo.class)))
                .thenThrow(new DataIntegrityViolationException("uk_articulo_nombre_lower"));

        // Act & Assert
        assertThatThrownBy(() -> articuloService.modificar(new ModificarArticuloCommand("PT-00001", "Cadena", null)))
                .isInstanceOf(NombreDuplicadoException.class)
                .hasMessage("Ya existe un artículo con el nombre Cadena");
    }
}
