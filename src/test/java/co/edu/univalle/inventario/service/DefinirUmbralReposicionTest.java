package co.edu.univalle.inventario.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.univalle.inventario.command.DefinirUmbralCommand;
import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.EstadoExistencias;
import co.edu.univalle.inventario.model.TipoArticulo;
import co.edu.univalle.inventario.notificaciones.NotificadorStock;
import co.edu.univalle.inventario.repository.ArticuloRepository;
import co.edu.univalle.inventario.repository.ConsecutivoRepository;
import co.edu.univalle.inventario.validator.ArticuloValidator;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Prueba que ArticuloService.definirUmbral pasa a NotificadorStock el estado de existencias de antes del cambio, para
 * que se avise la reposición cuando el nuevo umbral saca al artículo de "Stock bajo".
 */
class DefinirUmbralReposicionTest {

    private final ArticuloRepository articulos = mock(ArticuloRepository.class);
    private final ConsecutivoRepository consecutivos = mock(ConsecutivoRepository.class);
    private final NotificadorStock notificador = mock(NotificadorStock.class);
    private final ArticuloService servicio = new ArticuloService(
            articulos, consecutivos, new ArticuloValidator(articulos), notificador);

    private Articulo articuloConExistencias(String existencias, String umbral) {
        Articulo articulo = Articulo.nuevo(TipoArticulo.PRODUCTO_TERMINADO, "PT-00001", "Cadena", null);
        articulo.definirUmbral(new BigDecimal(umbral));
        articulo.incrementarExistencias(new BigDecimal(existencias));
        when(articulos.findBloqueadoByCodigo("PT-00001")).thenReturn(Optional.of(articulo));
        when(articulos.saveAndFlush(articulo)).thenReturn(articulo);
        return articulo;
    }

    @Test
    void deberia_avisar_la_reposicion_si_bajar_el_umbral_saca_al_articulo_de_stock_bajo() {
        Articulo articulo = articuloConExistencias("4", "10");

        servicio.definirUmbral(new DefinirUmbralCommand("PT-00001", "3"));

        verify(notificador).notificarReposicion(articulo, EstadoExistencias.STOCK_BAJO);
        assertThat(articulo.estadoExistencias()).isEqualTo(EstadoExistencias.NORMAL);
    }

    @Test
    void deberia_pasar_el_estado_normal_cuando_el_articulo_no_estaba_en_stock_bajo() {
        Articulo articulo = articuloConExistencias("40", "10");

        servicio.definirUmbral(new DefinirUmbralCommand("PT-00001", "50"));

        verify(notificador).notificarReposicion(articulo, EstadoExistencias.NORMAL);
        assertThat(articulo.estadoExistencias()).isEqualTo(EstadoExistencias.STOCK_BAJO);
    }
}
