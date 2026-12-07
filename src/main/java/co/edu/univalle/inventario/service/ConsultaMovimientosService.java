package co.edu.univalle.inventario.service;

import co.edu.univalle.inventario.command.ConsultarMovimientosCommand;
import co.edu.univalle.inventario.dto.HistorialMovimientosDto;
import co.edu.univalle.inventario.dto.MovimientoHistorialDto;
import co.edu.univalle.inventario.exception.ArticuloNoEncontradoException;
import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.Movimiento;
import co.edu.univalle.inventario.repository.ArticuloRepository;
import co.edu.univalle.inventario.repository.HistorialMovimientosRepository;
import co.edu.univalle.inventario.validator.ConsultaMovimientosValidator;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consulta paginada del historial de movimientos de un artículo (HU_CUTIT_16). Solo lee, por eso la transacción es
 * de solo lectura.
 */
@Service
@RequiredArgsConstructor
public class ConsultaMovimientosService {

    private static final int TAMANO_PAGINA = 20;

    private final ArticuloRepository articuloRepository;
    private final HistorialMovimientosRepository historialRepository;
    private final ConsultaMovimientosValidator validator;

    /**
     * Valida los parámetros, comprueba que el artículo exista y entrega la página pedida del historial.
     *
     * @param command código, filtros y página recibidos
     * @return el historial del artículo, o un mensaje si no hay movimientos con los filtros indicados
     * @throws co.edu.univalle.inventario.exception.SolicitudInvalidaException si algún parámetro es inválido
     * @throws ArticuloNoEncontradoException si no existe un artículo con ese código
     */
    @Transactional(readOnly = true)
    public HistorialMovimientosDto consultar(ConsultarMovimientosCommand command) {
        String codigo = validator.validarCodigo(command.codigo());
        Articulo articulo = articuloRepository.findByCodigo(codigo)
                .orElseThrow(() -> new ArticuloNoEncontradoException(codigo));
        LocalDate desde = validator.validarFecha(command.fechaDesde(), "Fecha desde");
        LocalDate hasta = validator.validarFecha(command.fechaHasta(), "Fecha hasta");
        validator.validarRango(desde, hasta);
        String tipo = validator.validarTipoMovimiento(command.tipoMovimiento());
        int pagina = validator.validarPagina(command.pagina());

        Page<Movimiento> resultado = historialRepository.consultar(
                articulo.getId(), desde, hasta, tipo, PageRequest.of(pagina - 1, TAMANO_PAGINA));
        if (resultado.getTotalElements() == 0) {
            String mensaje = "No se encontraron movimientos para el artículo %s con los filtros indicados"
                    .formatted(codigo);
            return new HistorialMovimientosDto(codigo, articulo.getNombre(), mensaje, List.of(), 1, 0);
        }
        List<MovimientoHistorialDto> movimientos = resultado.getContent().stream()
                .map(MovimientoHistorialDto::de)
                .toList();
        return new HistorialMovimientosDto(
                codigo, articulo.getNombre(), null, movimientos, pagina, resultado.getTotalPages());
    }
}
