package co.edu.univalle.inventario.repository;

import co.edu.univalle.inventario.model.Movimiento;
import java.time.LocalDate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Repositorio de la consulta del historial de movimientos (DAO, Data Access Layer; HU_CUTIT_16). Solo lee: los
 * movimientos se guardan con el MovimientoRepository.
 */
public interface HistorialMovimientosRepository extends Repository<Movimiento, Long> {

    /**
     * Consulta los movimientos de un artículo con filtros opcionales. Un filtro nulo no restringe nada: se compara el
     * campo consigo mismo, lo que siempre es verdadero. Las fechas límite quedan incluidas.
     *
     * @param articuloId identificador del artículo consultado
     * @param desde Fecha desde, o null para no limitar por el inicio
     * @param hasta Fecha hasta, o null para no limitar por el final
     * @param tipo "Ingreso" o "Salida", o null para incluir ambos tipos
     * @param pageable página pedida
     * @return movimientos por Fecha descendente y, a igual Fecha, por orden de registro descendente
     */
    @Query(value = "SELECT m FROM Movimiento m WHERE m.articulo.id = :articuloId "
            + "AND m.fecha >= COALESCE(:desde, m.fecha) AND m.fecha <= COALESCE(:hasta, m.fecha) "
            + "AND m.tipo = COALESCE(:tipo, m.tipo) "
            + "ORDER BY m.fecha DESC, m.fechaRegistro DESC, m.id DESC",
            countQuery = "SELECT COUNT(m) FROM Movimiento m WHERE m.articulo.id = :articuloId "
                    + "AND m.fecha >= COALESCE(:desde, m.fecha) AND m.fecha <= COALESCE(:hasta, m.fecha) "
                    + "AND m.tipo = COALESCE(:tipo, m.tipo)")
    Page<Movimiento> consultar(@Param("articuloId") Long articuloId, @Param("desde") LocalDate desde,
            @Param("hasta") LocalDate hasta, @Param("tipo") String tipo, Pageable pageable);
}
